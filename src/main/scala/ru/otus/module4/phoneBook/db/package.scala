package ru.otus.module4.phoneBook

import com.zaxxer.hikari.HikariDataSource
import io.getquill.*
import io.getquill.util.LoadConfig
import liquibase.Liquibase
import liquibase.database.jvm.JdbcConnection
import liquibase.resource.ClassLoaderResourceAccessor
import org.slf4j.LoggerFactory
import ru.otus.module4.phoneBook.configuration.Config
import zio.*

package object db {
  private val log = LoggerFactory.getLogger("ru.otus.module4.phoneBook.db")

  type DataSource = javax.sql.DataSource

  object Ctx extends PostgresZioJdbcContext(Escape)

  def hikariDS: HikariDataSource =
    new JdbcContextConfig(LoadConfig("db")).dataSource

  val zioDS: ZLayer[Any, Throwable, DataSource] =
    ZLayer.scoped {
      ZIO.acquireRelease(
        ZIO.attempt {
          val ds = hikariDS
          log.info("DataSource created, jdbc url = {}", ds.getJdbcUrl)
          ds: DataSource
        }
      ) {
        case ds: HikariDataSource => ZIO.attempt(ds.close()).orDie
        case _ => ZIO.unit
      }
    }

  object LiquibaseService {

    // НЕ ИСПОЛЬЗУЕТСЯ: сервис-объект с зависимостью от готового Liquibase.
    // Мы отказались от слоевой схемы миграции — migrate ниже покрывает ту же задачу,
    // но проще: сам создаёт Liquibase из конфига и пула, без промежуточных слоёв
    // и без отдельного соединения (см. App: один пул вместо двух).
    //    trait Service {
    //      def performMigration: ZIO[Liquibase, Throwable, Unit]
    //    }
    //
    //    final class Impl extends Service {
    //      override def performMigration: ZIO[Liquibase, Throwable, Unit] =
    //        ZIO.serviceWithZIO[Liquibase] { liquibase =>
    //          ZIO.attempt(liquibase.update("dev"))
    //        }
    //    }
    //
    //    def performMigration: ZIO[Service & Liquibase, Throwable, Unit] =
    //      ZIO.serviceWithZIO[Service](_.performMigration)
    //
    //    val live: ULayer[Service] = ZLayer.succeed(new Impl)

    /** Миграция без промежуточных слоёв: строит Liquibase из конфига и пула. */
    def migrate: RIO[Config & DataSource, Unit] =
      ZIO.scoped {
        for {
          config <- ZIO.service[Config]
          ds <- ZIO.service[DataSource]
          conn <- ZIO.fromAutoCloseable(ZIO.attempt(ds.getConnection))
          _ <- ZIO.attempt {
            val accessor = new ClassLoaderResourceAccessor()
            try {
              val jdbc = new JdbcConnection(conn)
              val lb = new Liquibase(config.liquibase.changeLog, accessor, jdbc)
              lb.update("dev")
            } finally accessor.close()
          }
        } yield ()
      }

    // НЕ ИСПОЛЬЗУЕТСЯ: слой создавал Liquibase как управляемый ресурс со СВОИМ
    // соединением из пула. В новом App миграция идёт через migrate (слой migration),
    // а liquibaseLayer нужен был только старой цепочке performMigration + Service + live.
    // К тому же держать Liquibase «живым» всё время работы сервера незачем:
    // он нужен лишь на время миграции.
    //    val liquibaseLayer: ZLayer[Config & DataSource, Throwable, Liquibase] =
    //      ZLayer.scoped {
    //        for {
    //          config <- ZIO.service[Config]
    //          ds     <- ZIO.service[DataSource]
    //          conn   <- ZIO.acquireRelease(ZIO.attempt(ds.getConnection))(c => ZIO.attempt(c.close()).orDie)
    //          jdbc    = new JdbcConnection(conn)
    //          accessor <- ZIO.acquireRelease(
    //            ZIO.attempt(new ClassLoaderResourceAccessor())
    //          )(a => ZIO.attempt(a.close()).orDie)
    //          liquibase <- ZIO.acquireRelease(
    //            ZIO.attempt(new Liquibase(config.liquibase.changeLog, accessor, jdbc))
    //          )(_ => ZIO.unit)
    //        } yield liquibase
    //      }
  }
}
