ThisBuild / version := "0.1.0-SNAPSHOT"
ThisBuild / scalaVersion := "3.9.0"
Compile / run / fork := true
Compile / run / connectInput := true
Compile / run / javaOptions ++= Seq(
  "-Dconfig.resource=application-users.conf",
  "-Dliquibase.duplicateFileMode=WARN"
)

addCommandAlias("runUsers",
  """set Compile / run / javaOptions -= "-Dconfig.resource=application-users.conf"; set Compile / run / javaOptions += "-Dconfig.resource=application-users.conf"; runMain ru.otus.module4.homework.Main""")

addCommandAlias("runPhoneBook",
  """set Compile / run / javaOptions -= "-Dconfig.resource=application-phonebook.conf"; set Compile / run / javaOptions += "-Dconfig.resource=application-phonebook.conf"; runMain ru.otus.module4.phoneBook.Main""")

addCommandAlias("testPhoneBook",
  """set Test / javaOptions -= "-Dconfig.resource=application-phonebook.conf"; set Test / javaOptions += "-Dconfig.resource=application-phonebook.conf"; testOnly ru.otus.module4.phoneBook.PhoneBookServiceSpec""")

addCommandAlias("testPhoneBookCurl",
  """set Test / javaOptions -= "-Dconfig.resource=application-phonebook.conf"; set Test / javaOptions += "-Dconfig.resource=application-phonebook.conf"; testOnly ru.otus.module4.phoneBook.PhonebookApiCurlSpec""")

Test / fork := true
Test / javaOptions ++= Seq(
  "-Dconfig.resource=application-users.conf",
  "-Dliquibase.duplicateFileMode=WARN"
)

scalacOptions += "-source:future"
scalacOptions += "-source:3.9-migration"

val testcontainersScalaVersion = "0.44.1"

libraryDependencySchemes += "dev.zio" %% "zio-json" % VersionScheme.Always

lazy val root = (project in file("."))
  .settings(
    name := "scala-dev-mooc-2026-04",

    libraryDependencies ++= Seq(

      // ScalaTest
      "org.scalactic" %% "scalactic" % "3.2.20",
      "org.scalatest" %% "scalatest" % "3.2.20" % Test,

      // Cats
      "org.typelevel" %% "cats-core" % "2.13.0",

      // Cats Effect
      "org.typelevel" %% "cats-effect" % "3.7.1",
      "org.typelevel" %% "munit-cats-effect" % "2.2.1" % Test,

      // ZIO
      "dev.zio" %% "zio" % "2.1.27",
      "dev.zio" %% "zio-interop-cats" % "23.1.0.15",
      "dev.zio" %% "zio-json" % "1.1.0",

      // ZIO Config
      "dev.zio" %% "zio-config" % "4.1.3",
      "dev.zio" %% "zio-config-magnolia" % "4.1.3",
      "dev.zio" %% "zio-config-typesafe" % "4.1.3",
      "dev.zio" %% "zio-config-refined" % "4.1.3",

      // ZIO Test
      "dev.zio" %% "zio-test" % "2.1.27" % Test,
      "dev.zio" %% "zio-test-sbt" % "2.1.27" % Test,
      "dev.zio" %% "zio-test-magnolia" % "2.1.27" % Test,

      // testcontainers
      "com.dimafeng" %% "testcontainers-scala-core" % testcontainersScalaVersion % Test,
      "com.dimafeng" %% "testcontainers-scala-postgresql" % testcontainersScalaVersion % Test,

      // ZIO HTTP
      "dev.zio" %% "zio-http" % "3.12.0",
      "io.getquill" %% "quill-jdbc-zio" % "4.8.6",

      // FS2
      "co.fs2" %% "fs2-core" % "3.16.0",
      "co.fs2" %% "fs2-io" % "3.16.0",

      // HTTP4s
      "org.http4s" %% "http4s-ember-server" % "0.23.39",
      "org.http4s" %% "http4s-ember-client" % "0.23.39",
      "org.http4s" %% "http4s-dsl" % "0.23.39",
      "org.http4s" %% "http4s-circe" % "0.23.39",

      // Config
      "com.github.pureconfig" %% "pureconfig-core" % "0.17.12",
      "com.github.pureconfig" %% "pureconfig-cats-effect" % "0.17.12",

      // Logs
      "ch.qos.logback" % "logback-classic" % "1.6.8",
      "org.typelevel.log4cats" %% "log4cats-slf4j" % "2.7.1",

      // Circe
      "io.circe" %% "circe-generic" % "0.14.17",
      "io.circe" %% "circe-parser" % "0.14.17",

      // Database
      "org.postgresql" % "postgresql" % "42.7.15",
      "com.zaxxer" % "HikariCP" % "7.1.0",
      "org.liquibase" % "liquibase-core" % "5.0.5",
    )
  )
