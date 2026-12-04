package ru.otus.module3.cats.http4s.homework

import ru.otus.module3.cats.http4s.homework.AppLogger.logger
import ru.otus.module3.cats.http4s.*
import cats.effect.{IO, IOApp, Resource}
import cats.syntax.all.*
import com.comcast.ip4s.{Host, Port}
import org.http4s.dsl.io.*
import org.http4s.ember.server.EmberServerBuilder
import org.http4s.implicits.*
import org.http4s.server.middleware.Logger
import org.http4s.server.{Router, Server}
import org.http4s.{EntityEncoder, HttpApp, HttpRoutes}
import pureconfig.*
import pureconfig.module.catseffect.syntax.*

final case class AppConfig(host: String, port: Int) derives ConfigReader

object Main {

  val helloWorldService = HttpRoutes.of[IO] {
    case GET -> Root / "hello" / name =>
      Ok(s"Hello, $name.")
  }

  def parseHostPort(cfg: AppConfig): IO[(Host, Port)] =
    (Host.fromString(cfg.host), Port.fromInt(cfg.port)) match {
      case (Some(host), Some(port)) => IO.pure((host, port))
      case _ =>
        IO.raiseError(new RuntimeException(
            s"Некорректный конфиг: host=${cfg.host}, port=${cfg.port}"))
          .onError { case e => logger.error(e.getMessage) }
    }

  /** Сборка всего приложения: сервисы + middleware.
   * Используется и сервером, и тестами (без запуска сервера).
   * logResponseBody — параметр под тесты: в них тела ответов в лог не нужны.
   * Тесты здесь: src/test/scala/ru/otus/module3/cats/http4s/homework/SlowServiceSpec.scala
   */
  def httpApp(logResponseBody: Boolean = true): Resource[IO, HttpApp[IO]] =
    for {
      counterService <- CounterService.make.toResource
      tweetService <- TweetService.make.toResource
      streamService <- StreamService.make.toResource
    } yield Logger.httpApp(true, logResponseBody)(
      Router(
        "/"    -> (helloWorldService <+> counterService.routes <+> streamService.routes),
        "/api" -> tweetService.routes
      ).orNotFound
    )

  def makeServer(cfg: AppConfig): Resource[IO, Server] =
    httpApp().flatMap { app =>
      parseHostPort(cfg).toResource.flatMap { case (host, port) =>
        EmberServerBuilder
          .default[IO]
          .withHost(host)
          .withPort(port)
          .withHttpApp(app)
          .build
      }
    }
}

object mainServer extends IOApp.Simple {
  def run: IO[Unit] =
    ConfigSource.default.at("app").loadF[IO, AppConfig]().flatMap { cfg =>
      Main.makeServer(cfg).use(_ => IO.never).void
    }
}
