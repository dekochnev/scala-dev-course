package ru.otus.module4

import ru.otus.module4.homework.configuration.{Config, Configuration}
import ru.otus.module4.homework.dao.entity.{Role, RoleCode, User}
import ru.otus.module4.homework.dao.repository.UserRepository
import UserRepository.*
import ru.otus.module4.homework.services.UserService
import UserService.*
import ru.otus.module4.homework.db.{DataSource, LiquibaseService}
import zio.*
import zio.test.*
import zio.test.TestAspect.sequential

import java.util.UUID

object UserServiceSpec extends ZIOSpecDefault {

  private val users = List(
    User(UUID.randomUUID().toString, scala.util.Random.nextString(15), scala.util.Random.nextString(30), scala.util.Random.nextInt(120)),
    User(UUID.randomUUID().toString, scala.util.Random.nextString(15), scala.util.Random.nextString(30), scala.util.Random.nextInt(120)),
    User(UUID.randomUUID().toString, scala.util.Random.nextString(15), scala.util.Random.nextString(30), scala.util.Random.nextInt(120)),
    User(UUID.randomUUID().toString, scala.util.Random.nextString(15), scala.util.Random.nextString(30), scala.util.Random.nextInt(120)),
    User(UUID.randomUUID().toString, scala.util.Random.nextString(15), scala.util.Random.nextString(30), scala.util.Random.nextInt(120)),
    User(UUID.randomUUID().toString, scala.util.Random.nextString(15), scala.util.Random.nextString(30), scala.util.Random.nextInt(120)),
    User(UUID.randomUUID().toString, scala.util.Random.nextString(15), scala.util.Random.nextString(30), scala.util.Random.nextInt(120)),
    User(UUID.randomUUID().toString, scala.util.Random.nextString(15), scala.util.Random.nextString(30), scala.util.Random.nextInt(120)),
    User(UUID.randomUUID().toString, scala.util.Random.nextString(15), scala.util.Random.nextString(30), scala.util.Random.nextInt(120)),
    User(UUID.randomUUID().toString, scala.util.Random.nextString(15), scala.util.Random.nextString(30), scala.util.Random.nextInt(120))
  )

  private val Manager = RoleCode("manager")
  private val ManagerRole = Role(Manager.code, "Manager")

  // Очистка базы перед прогоном тестов
  private val prepareDb: ZLayer[Config & UserService.Service & DataSource, Throwable, Unit] =
    ZLayer.fromZIO {
      for {
        _     <- LiquibaseService.migrate   // миграция создаёт таблицы идемпотентно (только по необходимости)
        users <- UserService.list()
        _     <- ZIO.foreachDiscard(users)(UserService.delete)
      } yield ()
    }

  private val testEnv: TaskLayer[UserRepository & UserService.UserService & DataSource] =
    ZLayer.make[UserRepository & UserService.UserService & DataSource](
      Configuration.live,
      TestContainer.postgres(),
      DBTransactor.test,
      LiquibaseService.live,
      UserRepository.live,
      UserService.live,
      prepareDb
    )

  override def spec: Spec[Any, Any] = suite("UserServiceSpec")(
    test("list users with role Manager should return empty List")(
      for {
        userService <- ZIO.service[UserService]
        result      <- userService.listUsersWithRole(Manager)
      } yield assertTrue(result.isEmpty)
    ),
    test("add user with role")(
      for {
        userService <- ZIO.service[UserService]
        _           <- userService.addUserWithRole(users.head, Manager)
        result      <- userService.listUsersDTO()
        target      = result.find(_.user.id == users.head.id)
      } yield assertTrue(
        target.isDefined,
        target.get.user == users.head,
        target.get.roles == Set(ManagerRole)
      )
    ),
    test("list users with role Manager should return entries")(
      for {
        userRepo    <- ZIO.service[UserRepository]
        userService <- ZIO.service[UserService]
        _           <- userRepo.createUsers(users.dropRight(1).tail)
        _           <- userService.addUserWithRole(users.last, Manager)
        result      <- userService.listUsersWithRole(Manager)
        target      = result.find(_.user.id == users.last.id)
      } yield assertTrue(
        target.isDefined,
        target.get.roles == Set(ManagerRole)
      )
    )
  ).provideLayerShared(testEnv) @@ sequential
}
