package ru.otus.module4

import liquibase.Liquibase
import liquibase.database.jvm.JdbcConnection
import liquibase.resource.ClassLoaderResourceAccessor
import ru.otus.module4.homework.db.LiquibaseService
import zio.test.TestAspect.*
import zio.{RIO, Scope, ZIO, ZLayer}

object MigrationAspects {
  def migrateAndClean() =
    before(
      (LiquibaseService.migrate *> LiquibaseService.truncateTables).orDie
    )
}
