package ru.otus.module4.phoneBook

import ru.otus.module4.phoneBook.api.PhoneBookAPI
import ru.otus.module4.phoneBook.configuration.{Api, Configuration}
import ru.otus.module4.phoneBook.dao.repositories.{AddressRepository, PhoneRecordRepository}
import ru.otus.module4.phoneBook.db.{DataSource, LiquibaseService}
import ru.otus.module4.phoneBook.services.PhoneBookService
import zio.*
import zio.http.*

object App {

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
      db.zioDS,
      migration,                  // таблицы готовы до старта сервера
      serverConfig,
      Server.live,
      PhoneRecordRepository.live,
      AddressRepository.live,
      PhoneBookService.live
    )
    // LiquibaseService.live, performMigration и liquibaseLayer — больше не используются здесь
}

/*  Тестовые запуски

curl -i -X POST http://localhost:8080/ \
  -H "Content-Type: application/json" \
  -d '{
    "phone": "+79001234567",
    "fio": "Иванов Иван Иванович",
    "zipCode": "603000",
    "address": "ул. Большая Покровская, 1"
  }'

HTTP/1.1 201 Created
content-type: application/json
date: Tue, 08 Dec 2026 17:36:53 GMT
content-length: 45

{"id":"c0868766-419a-419f-ae6a-1035f389fe52"}

curl -i -X PUT http://localhost:8080/phone/c0868766-419a-419f-ae6a-1035f389fe52 \
  -H "Content-Type: application/json" \
  -d '{
    "phone": "+79001234567",
    "fio": "Петров Пётр Петрович",
    "zipCode": "603155",
    "address": "ул. Рождественская, 12"
  }'
HTTP/1.1 200 Ok
date: Tue, 08 Dec 2026 17:37:41 GMT
content-length: 0



* */