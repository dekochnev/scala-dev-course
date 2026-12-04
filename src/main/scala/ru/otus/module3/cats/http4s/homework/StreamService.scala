package ru.otus.module3.cats.http4s.homework

import cats.effect.IO
import fs2.io.readInputStream
import fs2.Stream
import org.http4s.dsl.io.*
import org.http4s.HttpRoutes
import ru.otus.module3.cats.http4s.homework.AppLogger.logger
import scala.concurrent.duration.*


class StreamService {
  private val ResourcePath = "/data/gamlet-lozinskogo.txt"
  private val ParamsError = "chunk, total и time должны быть положительными целыми числами"

  private def resourceStream(chunkSize: Int, totalSize: Int, intervalSec: Int): Stream[IO, Byte] =
    readInputStream[IO](        // fs2.io
      IO(Option(getClass.getResourceAsStream(ResourcePath))
          .getOrElse(throw new RuntimeException(s"Файл $ResourcePath не найден в classpath"))),
        chunkSize = 8192,       // внутренний буфер чтения (фиксированный, не в контексте нашей задачи)
        closeAfterUse = true
      )
      .take(totalSize.toLong)   // ограничение из параметра :total
      .chunkN(chunkSize)        // Stream[IO, Chunk[Byte]] - куски данных для клиента (параметр :chunk)
      .evalMap { chunk =>
        IO.sleep(intervalSec.seconds) *>  // параметр :time
          IO(logger.info(s"Отправлен кусок на ${chunk.size} байт")) *>
            IO.pure(chunk)
      }
      .unchunks   // Stream[IO, Chunk[Byte]] -> fs2.Stream[IO, Byte]

  val routes: HttpRoutes[IO] = HttpRoutes.of[IO] {
    // /slow/:chunk/:total/:time
    case GET -> Root / "slow" / IntVar(chunkSize) / IntVar(totalSize) / IntVar(intervalSec) =>
      if (chunkSize > 0 && totalSize > 0 && intervalSec > 0)
        logger.info(s"Запрошен поток: частями по $chunkSize байт каждые $intervalSec сек, всего $totalSize байт") *>
          Ok(resourceStream(chunkSize, totalSize, intervalSec))
      else
        logger.error(s"$ParamsError (получено: chunk=$chunkSize, total=$totalSize, time=$intervalSec)") *>
          BadRequest(ParamsError)

    // ветка для запросов с ошибкой в параметрах: когда IntVar не сматчился (в случае строк) и др.
    case GET -> Root / "slow" / badChunk / badTotal / badTime =>
      logger.error(s"$ParamsError (получено: chunk=$badChunk, total=$badTotal, time=$badTime)") *>
        BadRequest(ParamsError)
  }

}

object StreamService {
  def make: IO[StreamService] = IO(new StreamService)
}
