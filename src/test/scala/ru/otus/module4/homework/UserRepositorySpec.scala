package ru.otus.module4.homework

import ru.otus.module4.homework.configuration.{Config, Configuration}
import ru.otus.module4.homework.dao.entity.{User, UserId}
import ru.otus.module4.homework.dao.repository.UserRepository
import ru.otus.module4.homework.dao.repository.UserRepository.*
import ru.otus.module4.homework.db.{DataSource, LiquibaseService}
import ru.otus.module4.homework.services.UserService
import ru.otus.module4.{DBTransactor, MigrationAspects, TestContainer}
import zio.test.*
import zio.test.Assertion.*
import zio.test.TestAspect.sequential
import zio.{TaskLayer, ZIO, ZLayer}

import java.util.UUID

object UserRepositorySpec extends ZIOSpecDefault {

  private def randStr(n: Int): String =
    scala.util.Random.alphanumeric.take(n).mkString

  val users = List.fill(10)(    // 10 разных результатов одного выражения
    User(UUID.randomUUID().toString, randStr(15), randStr(30), scala.util.Random.nextInt(120))
  )
  val usersGen = Gen.fromIterable(users)

  private val prepareDb: ZLayer[Config & UserService.Service & DataSource, Throwable, Unit] =
    ZLayer.fromZIO {
      for {
        _ <- LiquibaseService.migrate
        users <- UserService.list()
        _ <- ZIO.foreachDiscard(users)(UserService.delete)
      } yield ()
    }

  val testEnv: TaskLayer[UserRepository & UserService.Service & DataSource & Config] =
    ZLayer.make[UserRepository & UserService.Service & DataSource & Config](
      Configuration.live,
      TestContainer.postgres(),
      DBTransactor.test,
      LiquibaseService.live,
      UserRepository.live,
      UserService.live,
      prepareDb
    )

  def spec = (suite("UserRepositorySpec")(
    test("метод list возвращает пустую коллекцию, на пустой базе")(
      for {
        userRepo <- ZIO.service[UserRepository]
        result   <- userRepo.list()
      } yield assertTrue(result.isEmpty)
    ),

    test("методы create а затем findBy по созданному пользователю")(
      checkAll(usersGen) { user =>
        for {
          userRepo <- ZIO.service[UserRepository]
          userCreated <- userRepo.createUser(user)
          result <- userRepo.findUser(userCreated.typedId)
            .some.mapError(_ => new Exception("fetch failed"))
        } yield assert(userCreated.id)(equalTo(result.id)) &&
          assert(result.firstName)(equalTo(userCreated.firstName))
      }
    ),

    test("метод findBy по случайному id")(
      checkAll(usersGen, Gen.uuid) { (user, id) =>
        for {
          userRepo <- ZIO.service[UserRepository]
          created <- userRepo.createUser(user)  // в базе наш user
          result <- userRepo.findUser(UserId(id.toString()))  // поиск случайного user (id = Gen.uuid)
        } yield assert(result)(isNone)
      }
    ),

    test("метод update должен обновлять только целевого пользователя")(
      for {
        userRepo <- ZIO.service[UserRepository]
        users <- userRepo.createUsers(users)
        user = users.head
        newFirstName = "Petr"
        _ <- userRepo.updateUser(user.copy(firstName = newFirstName))
        updated <- userRepo.findUser(user.typedId).some.mapError(_ => new Exception("fetch failed"))
        all <- userRepo.list()
      } yield assert(updated.firstName)(equalTo(newFirstName)) &&
        assert(all.filter(_.id != user.id).toSet)(equalTo(users.filter(_.id != user.id).toSet))
    ),

    test("метод delete должен удалять только целевого пользователя")(
      for {
        userRepo <- ZIO.service[UserRepository]
        users <- userRepo.createUsers(users)
        user = users.last
        _ <- userRepo.deleteUser(user)
        all <- userRepo.list()

      } yield assert(all.length)(equalTo(9)) &&
        assert(all.toSet)(equalTo(users.filter(_.id != user.id).toSet))
    ),

    test("метод findByLastName должен находить пользователя")(
      for {
        userRepo <- ZIO.service[UserRepository]
        users <- userRepo.createUsers(users)
        user = users(5)
        result <- userRepo.findByLastName(user.lastName)
      } yield assert(result.length)(equalTo(1)) &&
        assert(result.head.lastName)(equalTo(user.lastName))
    )

  ) @@ MigrationAspects.migrateAndClean())
    .provideLayerShared(testEnv) @@ sequential

}