package ru.otus.module4.homework

import ru.otus.module4.phoneBook.api.PhoneBookAPI
import ru.otus.module4.phoneBook.configuration.{Api, Configuration}
import ru.otus.module4.phoneBook.dao.repositories.{AddressRepository, PhoneRecordRepository}
import ru.otus.module4.phoneBook.db.{DataSource, LiquibaseService}
import ru.otus.module4.phoneBook.services.PhoneBookService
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

  val server: ZIO[Scope, Throwable, Nothing] =
    Server.serve(PhoneBookAPI.api).provide(
      Configuration.live,
//      db.zioDS,
//      migration,                  // таблицы готовы до старта сервера
//      serverConfig,
//      Server.live,
//      PhoneRecordRepository.live,
//      AddressRepository.live,
//      PhoneBookService.live
    )
    // LiquibaseService.live, performMigration и liquibaseLayer — больше не используются здесь

