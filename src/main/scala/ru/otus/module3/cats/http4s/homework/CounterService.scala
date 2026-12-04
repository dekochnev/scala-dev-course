package ru.otus.module3.cats.http4s.homework

import cats.effect.IO
import cats.effect.kernel.Ref
import io.circe.generic.auto.*
import io.circe.syntax.*
import org.http4s.HttpRoutes
import org.http4s.circe.*
import org.http4s.dsl.io.*
import ru.otus.module3.cats.http4s.homework.CounterService

class CounterService(counter: Ref[IO, Int]) {

  private case class CounterResponse(counter: Int)

  val routes: HttpRoutes[IO] = HttpRoutes.of[IO] {
    case GET -> Root / "counter" =>
      for {
        n <- counter.updateAndGet(_ + 1)
        // .asJson (из io.circe.syntax._) превращает объект в io.circe.Json, который вызывает
        // implicit Encoder[CounterResponse] (из io.circe.generic.auto._), и имена полей case class становятся ключами
        // дерева Json, которое Ok() превращает через EntityEncoder[IO, io.circe.Json] (из http4s-circe) в HTTP-ответ.
        resp <- Ok(CounterResponse(n).asJson)
      } yield resp
  }
}

object CounterService {
  def make: IO[CounterService] = Ref.of[IO, Int](0).map(new CounterService(_))
}
