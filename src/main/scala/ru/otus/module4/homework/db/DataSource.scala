package ru.otus.module4.homework
package db

import ru.otus.module4.homework.configuration.Configuration
import com.zaxxer.hikari.HikariDataSource
import liquibase.Liquibase
import liquibase.database.jvm.JdbcConnection
import liquibase.resource.ClassLoaderResourceAccessor
import org.slf4j.LoggerFactory
import io.getquill.{Escape, NamingStrategy, PostgresZioJdbcContext, SnakeCase, autoQuote}
import zio.*

private val log = LoggerFactory.getLogger("ru.otus.module4.homework.db")

type DataSource = javax.sql.DataSource

object Ctx extends PostgresZioJdbcContext(NamingStrategy(SnakeCase, Escape))

val zioDS: ZLayer[Configuration, Throwable, DataSource] =
  ZLayer.scoped {
    for {
      cfg <- ZIO.service[Configuration]
      ds  <- ZIO.acquireRelease(
        ZIO.attempt {
          val h = new HikariDataSource()
          h.setDriverClassName(cfg.db.driver)
          h.setJdbcUrl(cfg.db.url)
          h.setUsername(cfg.db.user)
          h.setPassword(cfg.db.password)
          log.info("DataSource created, jdbc url = {}", h.getJdbcUrl)
          h
        }
      ) { hds =>
        ZIO.attempt(hds.close()).orDie
      }
    } yield ds
  }

object LiquibaseService {

  // Миграция без промежуточных слоёв: строит Liquibase из конфига и пула.
  def migrate: RIO[Configuration & DataSource, Unit] =
    ZIO.scoped {
      for {
        config <- ZIO.service[Configuration]
        ds     <- ZIO.service[DataSource]
        conn   <- ZIO.fromAutoCloseable(ZIO.attempt(ds.getConnection))
        _      <- ZIO.attempt {
          val accessor = new ClassLoaderResourceAccessor()
          try {
            val jdbc = new JdbcConnection(conn)
            val lb   = new Liquibase(config.liquibase.changeLog, accessor, jdbc)
            lb.update("dev")
          } finally accessor.close()
        }
      } yield ()
    }

  def truncateTables: RIO[DataSource, Unit] =
    ZIO.serviceWith[DataSource] { ds =>
      val conn = ds.getConnection()
      try {
        val st = conn.createStatement()
        try st.executeUpdate("TRUNCATE TABLE users_to_roles, users, roles CASCADE")
        finally st.close()
      } finally conn.close()
    }

  // Слой-миграция: выполняется один раз при старте, до первых запросов.
  val live: ZLayer[Configuration & DataSource, Throwable, Unit] =
    ZLayer(migrate)
}
