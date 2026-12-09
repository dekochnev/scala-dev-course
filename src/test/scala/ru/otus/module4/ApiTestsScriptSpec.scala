package ru.otus.module4

import zio.*
import zio.test.*

import java.nio.file.{Files, Path, StandardCopyOption}
import java.nio.charset.StandardCharsets

object ApiTestsScriptSpec extends ZIOSpecDefault {

  // Извлекает скрипт из resources во временный файл и делает исполняемым.
  private def extractScript: ZIO[Any, Throwable, Path] = ZIO.attempt {
    val cl = getClass.getClassLoader
    val in = cl.getResourceAsStream("api_tests.sh")
    require(in != null, "api_tests.sh не найден в resources — проверь, что он в src/test/resources")
    val target = Files.createTempFile("api_tests", ".sh")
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
    test("bash-скрипт api_tests.sh проходит целиком") {
      for {
        script <- extractScript
        code <- runScript(script)
      } yield assertTrue(code == 0)
    }
  ) @@ TestAspect.sequential

}
