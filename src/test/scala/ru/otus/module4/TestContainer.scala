package ru.otus.module4

import com.dimafeng.testcontainers.PostgreSQLContainer
import org.testcontainers.utility.DockerImageName
import ru.otus.module4.homework.configuration.Config
import zio.{ZIO, ZLayer}

object TestContainer {

  def postgres(imageTag: String = "postgres:16-alpine"): ZLayer[Config, Throwable, PostgreSQLContainer] =
    ZLayer.scoped {
      ZIO.service[Config].flatMap { config =>
        ZIO.acquireRelease {
          ZIO.attemptBlocking {
            val container = new PostgreSQLContainer(
              dockerImageNameOverride = Some(DockerImageName.parse(imageTag)),
              databaseName = Some(config.testDatabaseName),
              pgUsername = Some("test"),
              pgPassword = Some("test")
            )
            container.start()
            container
          }.orDie
        }(container => ZIO.attemptBlocking(container.stop()).orDie)
      }
    }
}
