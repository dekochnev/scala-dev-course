package ru.otus.module4.homework
package api

import io.circe.parser.decode
import io.circe.syntax.*
import ru.otus.module4.homework.dao.entity.{Role, RoleCode, User}
import ru.otus.module4.homework.db.DataSource
import ru.otus.module4.homework.dto.*
import ru.otus.module4.homework.services.UserService
import ru.otus.module4.homework.services.UserService.UserNotFound
import zio.*
import zio.http.*
import zio.http.codec.PathCodec.string

import java.sql.SQLException
import java.util.UUID

object UserAPI {

  private def jsonResponse(json: String, status: Status = Status.Ok): Response =
    Response(
      status = status,
      headers = Headers(Header.ContentType(MediaType.application.json)),
      body = Body.fromString(json)
    )

  private def badRequest(message: String): Response =
    jsonResponse(Map("error" -> message).asJson.noSpaces, Status.BadRequest)

  val api: Routes[UserService.ServiceImpl & DataSource, Response] =
    Routes(
      // GET /user — список всех пользователей с ролями
      Method.GET / "user" -> handler { (_: Request) =>
        UserService
          .listUsersDTO()
          .map(dtos => jsonResponse(dtos.map(UserResponse.from).asJson.noSpaces))
          .catchAll(error => ZIO.succeed(badRequest(error.getMessage)))
      },

      // GET /user/find?lastName=... — поиск по фамилии (ДО /user/{id}!)
      Method.GET / "user" / "find" -> handler { (req: Request) =>
        req.queryParam("lastName") match {
          case Some(raw) =>
            val lastName = java.net.URLDecoder.decode(raw, java.nio.charset.StandardCharsets.UTF_8)
            ZIO.logInfo(s"lastName decoded = [$lastName]") *>
              UserService
                .findByLastName(lastName)
                .map(dtos => jsonResponse(dtos.map(UserResponse.from).asJson.noSpaces))
                .catchAll(error => ZIO.succeed(badRequest(error.getMessage)))
          case None =>
            ZIO.succeed(badRequest("query parameter 'lastName' is required"))
        }
      },

      // GET /user/{id} — один пользователь с ролями
      Method.GET / "user" / string("id") -> handler { (id: String, _: Request) =>
        UserService
          .findWithRoles(id)
          .flatMap {
            case Some(found) => ZIO.succeed(jsonResponse(UserResponse.from(found).asJson.noSpaces))
            case None        => ZIO.succeed(Response.status(Status.NotFound))
          }
          .catchAll(error => ZIO.succeed(badRequest(error.getMessage)))
      },

      // POST /user — создание; id генерируется здесь, в теле его нет
      Method.POST / "user" -> handler { (req: Request) =>
        (for {
          body <- req.body.asString
          dto  <- ZIO.fromEither(decode[UserCreateRequest](body))
          id    = UUID.randomUUID().toString
          user  = UserCreateRequest.toEntity(id, dto)
          _    <- UserService.create(user)
        } yield jsonResponse(Map("id" -> id).asJson.noSpaces, Status.Created))
          .catchAll(error => ZIO.succeed(badRequest(error.getMessage)))
      },

      // PUT /user/{id} — обновление
//      Method.PUT / "user" / string("id") -> handler { (id: String, req: Request) =>
//        (for {
//          body <- req.body.asString
//          dto  <- ZIO.fromEither(decode[UserUpdateRequest](body))
//          _ <- UserService.update(UserUpdateRequest.toEntity(id, dto))
//        } yield Response.ok)
//          .catchAll {
//            case _: UserNotFound => ZIO.succeed(Response.status(Status.NotFound))
//            case error           => ZIO.succeed(badRequest(error.getMessage))
//          }
//      },

      // PUT /user/{id} — обновление
      Method.PUT / "user" / string("id") -> handler { (id: String, req: Request) =>
        (for {
          body <- req.body.asString
          dto  <- ZIO.fromEither(decode[UserUpdateRequest](body))
          _    <- UserService.update(UserUpdateRequest.toEntity(id, dto))
        } yield Response.ok)
          .catchAll {
            case e: SQLException if e.getMessage.contains("not found") =>
              ZIO.succeed(Response.status(Status.NotFound))
            case error =>
              ZIO.succeed(badRequest(error.getMessage))
          }
      },

      // DELETE /user/{id}
      Method.DELETE / "user" / string("id") -> handler { (id: String, _: Request) =>
        UserService
          .findWithRoles(id)
          .flatMap {
            case Some(found) => UserService.delete(found.user).as(Response.status(Status.Ok))
            case None        => ZIO.succeed(Response.status(Status.NotFound))
          }
          .catchAll(error => ZIO.succeed(badRequest(error.getMessage)))
      },

      // POST /user/{id}/role — назначить роль существующему пользователю
      Method.POST / "user" / string("id") / "role" -> handler { (id: String, req: Request) =>
        (for {
          body <- req.body.asString
          dto  <- ZIO.fromEither(decode[AssignRoleRequest](body))
          _    <- UserService.assignRole(id, RoleCode(dto.roleCode))
        } yield Response.ok)
          .catchAll {
            case _: UserNotFound => ZIO.succeed(Response.status(Status.NotFound))
            case error           => ZIO.succeed(badRequest(error.getMessage))
          }
      },

      // GET /user/role/{code} — пользователи с ролью
      Method.GET / "user" / "role" / string("code") ->
        handler { (code: String, _: Request) =>
          UserService
            .listUsersWithRole(RoleCode(code))
            .map(dtos => jsonResponse(dtos.map(UserResponse.from).asJson.noSpaces))
            .catchAll(error => ZIO.succeed(badRequest(error.getMessage)))
        }
    )
}
