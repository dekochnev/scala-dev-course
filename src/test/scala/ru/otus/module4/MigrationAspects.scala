package ru.otus.module4

import ru.otus.module4.homework.db.LiquibaseService
import zio.test.TestAspect.*

object MigrationAspects {

  def migrateAndClean() =
    before(
      (LiquibaseService.migrate *> LiquibaseService.truncateTables).orDie
    )

}
