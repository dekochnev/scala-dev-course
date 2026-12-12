package ru.otus.module4.phoneBook

import zio.*
import zio.test.*

import java.nio.charset.StandardCharsets
import java.nio.file.{Files, Path, StandardCopyOption}

object PhonebookApiCurlSpec extends ZIOSpecDefault {
  val curlScript = "phonebook_api_tests.sh"

  def splitFileName(fileName: String): (String, String) = {
    val dotIndex = fileName.lastIndexOf('.')
    if (dotIndex > 0) {
      val (name, ext) = fileName.splitAt(dotIndex)
      (name, ext) // ext уже содержит точку, например ".sh"
    } else {
      (fileName, "") // Если точки нет, суффикс пустой
    }
  }

  // Извлекает скрипт из resources во временный файл и делает исполняемым
  private def extractScript: ZIO[Any, Throwable, Path] = ZIO.attempt {
    val cl = getClass.getClassLoader
    val in = cl.getResourceAsStream(curlScript)
    require(in != null, s"$curlScript не найден в resources — проверь, что он в src/test/resources")
    val target = (Files.createTempFile(_, _)).tupled(splitFileName(curlScript))
    Files.copy(in, target, StandardCopyOption.REPLACE_EXISTING)
    in.close()
    target.toFile.setExecutable(true)
    target
  }

  // Запускает скрипт через bash, печатает его вывод, возвращает код выхода.
  private def runScript(script: Path): ZIO[Any, Throwable, Int] =
    ZIO.attemptBlockingInterrupt {
      val process = new ProcessBuilder("bash", script.toAbsolutePath.toString)
        .redirectErrorStream(true)
        .start()
      val output = new String(process.getInputStream.readAllBytes(), StandardCharsets.UTF_8)
      println(output)
      process.waitFor()
    }

  override def spec: Spec[Any, Any] = suite("ApiTestsScript")(
    test(s"bash-скрипт $curlScript выполняется целиком") {
      for {
        script <- extractScript
        code <- runScript(script)
      } yield assertTrue(code == 0)
    }
  ) @@ TestAspect.sequential

}
