package ru.otus.module3.cats.http4s.homework

import cats.effect.{IO, Resource}
import munit.CatsEffectSuite
import org.http4s.Status.BadRequest
import org.http4s.client.Client
import org.http4s.client.dsl.Http4sClientDsl
import org.http4s.implicits.*

import scala.concurrent.duration.*

class SlowServiceSpec extends CatsEffectSuite with Http4sClientDsl[IO] {

  val clientRes: Resource[IO, Client[IO]] =
    Main.httpApp(logResponseBody = false).map(Client.fromHttpApp)

  test("counter инкрементируется") {
    clientRes.use { client =>
      for {
        r1 <- client.expect[String](uri"/counter")
        r2 <- client.expect[String](uri"/counter")
      } yield assertEquals(r2, """{"counter":2}""")
    }
  }

  test("slow: нечисловые параметры дают BadRequest") {
    clientRes.use { client =>
      client.get(uri"/slow/abc/1024/5") { resp =>
        IO(resp.status).assertEquals(BadRequest)
      }
    }
  }

  // проверка как делается нарезка на куски
  test("slow нарезает ответ на куски по chunk") {
    clientRes.use { client =>
      client.get(uri"/slow/80/300/1") { resp =>
        resp.body.chunks.compile.toList
          .map { chunks =>               // chunks: List[Chunk[Byte]] (внутри IO)
            chunks.map { chunk =>        // chunk: Chunk[Byte] (внутри List)
              chunk.size                 // Int — размер одного куска
            }                            // => List[Int] — внутри IO
          }
          .assertEquals(List(80, 80, 80, 60))
      }
    }
  }

  // chunk больше total: один кусок на весь объём
  test("slow при chunk > total отдаёт один кусок") {
    clientRes.use { client =>
      client.get(uri"/slow/100/25/1") { resp =>
        resp.body.chunks.compile.toList
          .map(_.map(_.size))
          .assertEquals(List(25))
      }
    }
  }

  // медленность: ответ течёт, а не вываливается сразу
  test("slow отдаёт данные с паузами") {
    clientRes.use { client =>
      for {
        start   <- IO.monotonic   // IO[FiniteDuration]
        _       <- client.get(uri"/slow/10/20/2")(_.body.compile.drain)
        elapsed <- IO.monotonic.map(_ - start)
      } yield assert(elapsed >= 4.seconds, s"прошло только $elapsed — паузы не работают")
    }
  }

  test("slow: нечисловые параметры дают BadRequest") {
    clientRes.use { client =>
      client.get(uri"/slow/abc/1000/5") { resp =>
        IO(resp.status).assertEquals(BadRequest)
      }
    }
  }

  test("slow: неположительные параметры дают BadRequest") {
    clientRes.use { client =>
      client.get(uri"/slow/-10/1000/5") { resp =>
        IO(resp.status).assertEquals(BadRequest)
      }
    }
  }

  test("slow: BadRequest содержит сообщение об ошибке") {
    val expected = "chunk, total и time должны быть положительными целыми числами"
    clientRes.use { client =>
      client.get(uri"/slow/abc/1000/5") { resp =>
        resp.as[String].assertEquals(expected)
      }
    }
  }

}
