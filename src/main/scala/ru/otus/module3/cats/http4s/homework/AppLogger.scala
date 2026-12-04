package ru.otus.module3.cats.http4s.homework

import cats.effect.IO
import org.typelevel.log4cats.slf4j.Slf4jFactory
import org.typelevel.log4cats.{LoggerFactory, LoggerName, Logger as Log}

object AppLogger {
  val loggerFactory: LoggerFactory[IO] = Slf4jFactory.create[IO]
  implicit val logger: Log[IO] = loggerFactory.getLogger(LoggerName("HomeworkApp"))
}
