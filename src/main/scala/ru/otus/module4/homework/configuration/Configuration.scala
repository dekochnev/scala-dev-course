package ru.otus.module4.homework
package configuration

import com.typesafe.config.ConfigFactory
import zio._

final case class DbConfig(driver: String, url: String, user: String, password: String)
final case class LiquibaseConfig(changeLog: String)
final case class Api(host: String, port: Int)
final case class Config(api: Api, db: DbConfig, liquibase: LiquibaseConfig, testDatabaseName: String)

type Configuration = Config

object Configuration:
  val live: TaskLayer[Configuration] =
    ZLayer.fromZIO:
      ZIO.attempt:
        val c = ConfigFactory.load()
        Config(
          api = Api(
            host = if (c.hasPath("api.host")) c.getString("api.host") else "0.0.0.0",
            port = if (c.hasPath("api.port")) c.getInt("api.port") else 8080
          ),
          db = DbConfig(
            driver   = c.getString("db.driverClassName"),
            url      = c.getString("db.jdbcUrl"),
            user     = c.getString("db.username"),
            password = c.getString("db.password")
          ),
          liquibase = LiquibaseConfig(
            changeLog =
              if (c.hasPath("liquibase.changeLog")) c.getString("liquibase.changeLog")
              else "db/changelog-users.xml"
          ),
          testDatabaseName = if (c.hasPath("test.database-name")) c.getString("test.database-name") else "test_database"
        )
