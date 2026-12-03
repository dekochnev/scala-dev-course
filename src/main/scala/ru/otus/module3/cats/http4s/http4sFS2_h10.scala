package ru.otus.module3.cats.http4s

import org.http4s.implicits.*
import cats.effect.{IO, IOApp, Resource}
import org.http4s.{EntityEncoder, Http, HttpRoutes}
import org.http4s.server.{Router, Server}
import org.http4s.ember.server.EmberServerBuilder
import org.http4s.dsl.io.*
import com.comcast.ip4s.{Host, Port}
import pureconfig.*
import pureconfig.generic.derivation.default.*
import pureconfig.module.catseffect.syntax.*
import org.http4s.server.middleware.Logger
import org.typelevel.log4cats.slf4j.Slf4jFactory
import org.typelevel.log4cats.slf4j.Slf4jLogger
import org.typelevel.log4cats.{Logger => Log, LoggerFactory, LoggerName}

val factory: LoggerFactory[IO] = Slf4jFactory.create[IO]
implicit val logger: Log[IO] = factory.getLogger(LoggerName("TweetService"))

final case class AppConfig(host: String, port: Int) derives ConfigReader

case class Tweet(id: Int, message: String)

implicit val tweetEncoder: EntityEncoder[IO, Tweet] =
  EntityEncoder.stringEncoder[IO].contramap(t => s"${t.id}: ${t.message}")

implicit val tweetsEncoder: EntityEncoder[IO, Seq[Tweet]] =
  EntityEncoder.stringEncoder[IO].contramap { tweets =>
    tweets.map(t => s"${t.id}: ${t.message}").mkString("\n")
  }

object TweetRepository {
  private val tweets: Map[Int, Tweet] = Map(
    1 -> Tweet(1, "Первый твит"),
    2 -> Tweet(2, "Второй твит"),
    3 -> Tweet(3, "Самый популярный твит")
  )

  def getPopularTweets(): IO[Seq[Tweet]] =
    IO(tweets.values.toSeq.sortBy(-_.id))

  def findTweet(tweetId: Int): IO[Option[Tweet]] =
    IO(tweets.get(tweetId))
}

object Main {
  implicit val loggerFactory: LoggerFactory[IO] = Slf4jFactory.create[IO]

  val helloWorldService = HttpRoutes.of[IO] {
    case GET -> Root / "hello" / name =>
      Ok(s"Hello, $name.")
  }

  def getPopularTweets(): IO[Seq[Tweet]] = TweetRepository.getPopularTweets()

  val tweetService = HttpRoutes.of[IO] {
    case GET -> Root / "tweets" / IntVar(tweetId) =>
      logger.info(s"Запрошен твит $tweetId") >>
      TweetRepository.findTweet(tweetId).flatMap {
        case Some(t) => Ok(t)
        case None => NotFound(s"Твит $tweetId не найден")
      }
    case GET -> Root / "tweets" / "popular" =>
      logger.info("Запрошены популярные твиты") *>
      getPopularTweets().flatMap(Ok(_))
  }

  val services = tweetService   // <+> helloWorldService

  val httpApp: Http[IO, IO] =
    Logger.httpApp(true, true)(
      Router(
        "/" -> helloWorldService,
        "/api" -> services
      ).orNotFound
    )

  def makeServer(cfg: AppConfig): Resource[IO, Server] =
    Resource.eval {
      (Host.fromString(cfg.host), Port.fromInt(cfg.port)) match {
        case (Some(host), Some(port)) => IO.pure((host, port))
        case _ => IO.raiseError(new RuntimeException(
          s"Некорректный конфиг: host=${cfg.host}, port=${cfg.port}"))
      }
    }.flatMap { case (host, port) =>
      EmberServerBuilder
        .default[IO]
        .withHost(host)
        .withPort(port)
        .withHttpApp(httpApp)
        .build
    }

}

object mainServer extends IOApp.Simple {
  def run: IO[Unit] =
    ConfigSource.default.at("app").loadF[IO, AppConfig]().flatMap { cfg =>
      Main.makeServer(cfg).use(_ => IO.never).void
    }
}
