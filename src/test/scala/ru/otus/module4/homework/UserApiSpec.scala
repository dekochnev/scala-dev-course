package ru.otus.module4.homework

import ru.otus.module4.homework.api.UserAPI
import ru.otus.module4.homework.configuration.{Config, Configuration}
import ru.otus.module4.homework.dao.repository.UserRepository
import ru.otus.module4.homework.db.{DataSource, LiquibaseService}
import ru.otus.module4.homework.services.UserService
import ru.otus.module4.{DBTransactor, TestContainer}
import zio.*
import zio.http.*
import zio.json.*
import zio.test.*
import zio.test.TestAspect.sequential

import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.time.Instant

object UserApiSpec extends ZIOSpecDefault {

  type BaseUrl = String

  // ---- Сервисы-обёртки ----

  // Клиент и базовый URL одним сервисом (не таскаем два параметра в каждом тесте)
  final case class Http(client: Client, base: BaseUrl) {

    private def send(req: Request): Task[(Int, String)] =
      client.batched(req).flatMap { res =>
        res.body.asString.map(b => (res.status.code, b))
      }

    def post(path: String, body: String): Task[(Int, String)] =
      send(Request.post(base + path, Body.fromString(body))
        .addHeader("Content-Type", "application/json"))

    def put(path: String, body: String): Task[(Int, String)] =
      send(Request.put(base + path, Body.fromString(body))
        .addHeader("Content-Type", "application/json"))

    def get(path: String): Task[(Int, String)] = send(Request.get(base + path))

    def delete(path: String): Task[(Int, String)] = send(Request.delete(base + path))

    // GET /user/find с url-энкодом — аналог curl -G --data-urlencode
    def find(lastName: String): Task[(Int, String)] =
      get(s"/user/find?lastName=${URLEncoder.encode(lastName, StandardCharsets.UTF_8)}")
  }

  // id из шага 1 — аналог переменной ID из bash-скрипта, общий на весь прогон.
  final case class TestState(ref: Ref[Option[String]]) {
    def getId: Task[String] = ref.get.flatMap {
      case Some(id) => ZIO.succeed(id)
      case None => ZIO.fail(new RuntimeException("id не получен на шаге 1"))
    }
    def set(id: String): UIO[Unit] = ref.set(Some(id))
  }

  // ---- Данные и DTO ----

  private val stamp    = Instant.now().getEpochSecond
  private val lastName = s"Иванов$stamp"  // уникальная фамилия прогона — аналог LAST_NAME=$(date +%s)

  private val createUserBody = s"""{"firstName":"Иван","lastName":"$lastName","age":30}"""
  private val updateUserBody = s"""{"firstName":"Иван","lastName":"$lastName","age":31}"""
  private val incompleteBody = """{"firstName":"Иван"}"""
  private val brokenJson     = """{"firstName": }"""
  private val emptyBody      = ""
  private val roleBody       = """{"roleCode":"User"}"""
  private val bogusRoleBody  = """{"roleCode":"NO_SUCH_ROLE"}"""
  private val nonexistentId  = "00000000-0000-0000-0000-000000000000"

  final case class CreatedId(id: String)
  object CreatedId { implicit val decoder: JsonDecoder[CreatedId] = DeriveJsonDecoder.gen }

  // Достаточное подмножество ответа; лишние поля (roles) декодер игнорирует
  final case class UserResp(id: String, firstName: String, lastName: String, age: Int)

  object UserResp { implicit val decoder: JsonDecoder[UserResp] = DeriveJsonDecoder.gen }

  // ---- Слои ----

  // Сервер поднимается 1 раз на весь прогон, BaseUrl несёт фактический порт
  private val runningServer: ZLayer[Server & UserService.Service & DataSource, Throwable, BaseUrl] =
    ZLayer.scoped {
      Server.install(UserAPI.api).map(port => s"http://localhost:$port")
    }

  private val httpLayer: URLayer[Client & BaseUrl, Http] =
    ZLayer.fromZIO {
      for {
        c <- ZIO.service[Client]; b <- ZIO.service[BaseUrl]
      } yield Http(c, b)
    }

  private val stateLayer: ULayer[TestState] =
    ZLayer.fromZIO(
      Ref.make(
        Option.empty[String]).map(TestState(_)
      )
    )

  private val testEnv: ZLayer[Any, Throwable, Http & TestState] =
    ZLayer.make[Http & TestState](
      Configuration.live,
      TestContainer.postgres(),
      DBTransactor.test,
      LiquibaseService.live,
      UserRepository.live,
      UserService.live,
      Server.defaultWithPort(0),
      runningServer,
      Client.default,
      httpLayer,
      stateLayer
    )

  // ---- Тесты (как повторяют тесты скрипта на bash/curl) ----

  override def spec: Spec[Any, Any] =
    suite("UserApiSpec")(

      test("0. сервер доступен (GET /user → 200)") {
        for {
          h <- ZIO.service[Http]
          (code, _) <- h.get("/user")
        } yield assertTrue(code == Status.Ok.code)
      },

      test("1. POST /user — создание (201)") {
        for {
          h  <- ZIO.service[Http]
          st <- ZIO.service[TestState]
          (code, body) <- h.post("/user", createUserBody)
          id <- ZIO.fromOption(body.fromJson[CreatedId].toOption)
            .orElseFail("не удалось извлечь id из ответа")
          _  <- st.set(id.id)
        } yield assertTrue(code == Status.Created.code)
      },

      test("2. GET /user — список всех (200, созданный в списке)") {
        for {
          h <- ZIO.service[Http]; st <- ZIO.service[TestState]
          id <- st.getId
          (code, body) <- h.get("/user")
          users <- ZIO.fromEither(body.fromJson[List[UserResp]])
        } yield assertTrue(code == Status.Ok.code, users.exists(_.id == id))
      },

      test("3. GET /user/{id} — один пользователь (200)") {
        for {
          h <- ZIO.service[Http]; st <- ZIO.service[TestState]
          id <- st.getId
          (code, body) <- h.get(s"/user/$id")
          user <- ZIO.fromEither(body.fromJson[UserResp])
        } yield assertTrue(code == Status.Ok.code, user.lastName == lastName)
      },

      test("4. GET /user/find — поиск по фамилии (200)") {
        for {
          h <- ZIO.service[Http]; st <- ZIO.service[TestState]
          id <- st.getId
          (code, body) <- h.find(lastName)
          users <- ZIO.fromEither(body.fromJson[List[UserResp]])
        } yield assertTrue(code == Status.Ok.code, users.exists(_.id == id))
      },

      test("5. PUT /user/{id} — обновление (200)") {
        for {
          h <- ZIO.service[Http]; st <- ZIO.service[TestState]
          id <- st.getId
          (code, _) <- h.put(s"/user/$id", updateUserBody)
        } yield assertTrue(code == Status.Ok.code)
      },

      test("6. GET /user/{id} — проверка обновления (age=31)") {
        for {
          h <- ZIO.service[Http]; st <- ZIO.service[TestState]
          id <- st.getId
          (_, body) <- h.get(s"/user/$id")
          user <- ZIO.fromEither(body.fromJson[UserResp])
        } yield assertTrue(user.age == 31)
      },

      test("7. POST /user/{id}/role — назначение роли (200)") {
        for {
          h <- ZIO.service[Http]; st <- ZIO.service[TestState]
          id <- st.getId
          (code, _) <- h.post(s"/user/$id/role", roleBody)
        } yield assertTrue(code == Status.Ok.code)
      },

      test("8. GET /user/role/User — выборка по роли (200)") {
        for {
          h <- ZIO.service[Http]; st <- ZIO.service[TestState]
          id <- st.getId
          (code, body) <- h.get("/user/role/User")
          users <- ZIO.fromEither(body.fromJson[List[UserResp]])
        } yield assertTrue(code == Status.Ok.code, users.exists(_.id == id))
      },

      test("9. GET /user/{id} — несуществующий id (404)") {
        for {
          h <- ZIO.service[Http]
          (code, _) <- h.get(s"/user/$nonexistentId")
        } yield assertTrue(code == Status.NotFound.code)
      },

      test("10. PUT /user/{id} — несуществующий id (404)") {
        for {
          h <- ZIO.service[Http]
          (code, _) <- h.put(s"/user/$nonexistentId", updateUserBody)
        } yield assertTrue(code == Status.NotFound.code)
      },

      test("11. DELETE /user/{id} — несуществующий id (404)") {
        for {
          h <- ZIO.service[Http]
          (code, _) <- h.delete(s"/user/$nonexistentId")
        } yield assertTrue(code == Status.NotFound.code)
      },

      test("12. POST /user — битый JSON (400)") {
        for {
          h <- ZIO.service[Http]
          (code, _) <- h.post("/user", brokenJson)
        } yield assertTrue(code == Status.BadRequest.code)
      },

      test("13. POST /user — пустое тело (400)") {
        for {
          h <- ZIO.service[Http]
          (code, _) <- h.post("/user", emptyBody)
        } yield assertTrue(code == Status.BadRequest.code)
      },

      test("14. POST /user — без обязательных полей (400)") {
        for {
          h <- ZIO.service[Http]
          (code, _) <- h.post("/user", incompleteBody)
        } yield assertTrue(code == Status.BadRequest.code)
      },

      test("15. GET /user/find — без lastName (400)") {
        for {
          h <- ZIO.service[Http]
          (code, _) <- h.get("/user/find")
        } yield assertTrue(code == Status.BadRequest.code)
      },

      test("16. POST /user/{id}/role — несуществующая роль (400)") {
        for {
          h <- ZIO.service[Http]; st <- ZIO.service[TestState]
          id <- st.getId
          (code, _) <- h.post(s"/user/$id/role", bogusRoleBody)
        } yield assertTrue(code == Status.BadRequest.code)
      },

      test("17. DELETE /user/{id} — удаление (200)") {
        for {
          h <- ZIO.service[Http]; st <- ZIO.service[TestState]
          id <- st.getId
          (code, _) <- h.delete(s"/user/$id")
        } yield assertTrue(code == Status.Ok.code)
      },

      test("18. GET /user/{id} — удалённый пользователь (404)") {
        for {
          h <- ZIO.service[Http]; st <- ZIO.service[TestState]
          id <- st.getId
          (code, _) <- h.get(s"/user/$id")
        } yield assertTrue(code == Status.NotFound.code)
      },

      test("19. GET /user/find — удалённый отсутствует в поиске") {
        for {
          h <- ZIO.service[Http]; st <- ZIO.service[TestState]
          id <- st.getId
          (_, body) <- h.find(lastName)
          users <- ZIO.fromEither(body.fromJson[List[UserResp]])
        } yield assertTrue(!users.exists(_.id == id))
      }

    ).provideLayerShared(testEnv) @@ sequential
}
