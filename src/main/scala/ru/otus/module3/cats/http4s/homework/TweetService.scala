package ru.otus.module3.cats.http4s.homework
// Это учебное приложение из мануала https://http4s.org/v1/docs/service.html
import cats.effect.IO
import org.http4s.dsl.io.*
import org.http4s.{EntityEncoder, HttpRoutes}
import AppLogger.logger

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

class TweetService {

  val routes: HttpRoutes[IO] = HttpRoutes.of[IO] {
    case GET -> Root / "tweets" / IntVar(tweetId) =>
      logger.info(s"Запрошен твит $tweetId") >>
        TweetRepository.findTweet(tweetId).flatMap {
          case Some(t) => Ok(t)
          case None => NotFound(s"Твит $tweetId не найден")
        }
    case GET -> Root / "tweets" / "popular" =>
      logger.info("Запрошены популярные твиты") *>
        TweetRepository.getPopularTweets().flatMap(Ok(_))
  }

}

object TweetService {
  def make: IO[TweetService] = IO(new TweetService)
}
