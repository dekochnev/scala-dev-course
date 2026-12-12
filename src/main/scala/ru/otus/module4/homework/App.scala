package ru.otus.module4.homework

//import ru.otus.module4.homework.api.UserAPI
import ru.otus.module4.homework.configuration.*
import ru.otus.module4.homework.dao.entity.User
import ru.otus.module4.homework.dao.repository.*
import ru.otus.module4.homework.db.{DataSource, LiquibaseService, zioDS}
import zio.*
import zio.http.*

object App:

  private val serverConfig: ZLayer[Configuration, Nothing, Server.Config] =
    ZLayer.fromZIO {
      ZIO.service[Configuration].map { cfg =>
        Server.Config.default.binding(cfg.api.host, cfg.api.port)
      }
    }

  private val migration: ZLayer[Configuration & DataSource, Throwable, Unit] =
    ZLayer.fromZIO(LiquibaseService.migrate)

/*  val server: ZIO[Scope, Throwable, Nothing] =
    Server.serve(UserAPI.api).provide(
      Configuration.live,
      db.zioDS,
      migration,
      serverConfig,
      Server.live
      UserRepository.live,
    )*/

/*  val server: ZIO[Any, Throwable, List[User]] =
    ZIO.serviceWithZIO[UserRepository.Service] { repo =>
        LiquibaseService.migrate *> repo.list()
      }
      .debug("users")
      .provide(
        Configuration.live,
        zioDS,
        LiquibaseService.layer,
        UserRepository.live,
        UserService.live
      )*/

  val server: ZIO[Any, Throwable, List[User]] =
    ZIO.serviceWithZIO[UserRepository.Service](_.list())
      .debug("users")
      .provide(
        Configuration.live,
        zioDS,
        migration,
        UserRepository.live
      )
