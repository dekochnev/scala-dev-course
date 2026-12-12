package ru.otus.module4.homework.dao.repository

import io.getquill.*
import io.getquill.context.ZioJdbc.*
import ru.otus.module4.homework.dao.entity.*
import ru.otus.module4.homework.db
import ru.otus.module4.homework.services.UserService.UserNotFound
import zio.*

import java.sql.SQLException

inline given userMeta: SchemaMeta[User] =
  schemaMeta[User]("users")   // колонки строятся через Ctx по стратегии SnakeCase

inline given roleMeta: SchemaMeta[Role] =
  schemaMeta[Role]("roles")

inline given userToRoleMeta: SchemaMeta[UserToRole] =
  schemaMeta[UserToRole]("users_to_roles")

object UserRepository {
  import db.Ctx.*

  type UserRepository = Service

  trait Service {
    def findUser(userId: UserId): QIO[Option[User]]
    def createUser(user: User): QIO[User]
    def createUsers(users: List[User]): QIO[List[User]]
    def updateUser(user: User): QIO[Unit]
    def deleteUser(user: User): QIO[Unit]
    def findByLastName(lastName: String): QIO[List[User]]
    def list(): QIO[List[User]]
    def userRoles(userId: UserId): QIO[List[Role]]
    def insertRoleToUser(roleCode: RoleCode, userId: UserId): QIO[Unit]
    def listUsersWithRole(roleCode: RoleCode): QIO[List[User]]
    def findRoleByCode(roleCode: RoleCode): QIO[Option[Role]]
  }

  final class ServiceImpl extends Service {
    inline def userToRoleSchema =
      querySchema[UserToRole](
        "users_to_roles",
        _.roleId -> "role_code"
      )

    def findUser(userId: UserId): QIO[Option[User]] =
      run(query[User].filter(u => u.id == lift(userId.id))).map(_.headOption)

    def createUser(user: User): QIO[User] =
      run(query[User].insertValue(lift(user))).map(_ => user)

    def createUsers(users: List[User]): QIO[List[User]] =
      run(liftQuery(users).foreach(u => query[User].insertValue(u))).as(users)

    def updateUser(user: User): QIO[Unit] =
      run(query[User].filter(u => u.id == lift(user.id)).updateValue(lift(user)))
        .flatMap {
          case 0L =>
            ZIO.fail(new SQLException(s"User with id=${user.id} not found"))
          case _ =>
            ZIO.unit
        }

    def deleteUser(user: User): QIO[Unit] =
      run(query[User].filter(u => u.id == lift(user.id)).delete).unit

    def findByLastName(lastName: String): QIO[List[User]] =
      run(query[User].filter(u => u.lastName == lift(lastName)))

    def list(): QIO[List[User]] =
      run(query[User])

    def userRoles(userId: UserId): QIO[List[Role]] =
      run {
        query[Role]
          .join(userToRoleSchema)
          .on((r, ur) => ur.roleId == r.code && ur.userId == lift(userId.id))
          .map { case (r, _) => r }
      }

    def insertRoleToUser(roleCode: RoleCode, userId: UserId): QIO[Unit] =
      run {
        userToRoleSchema
          .insertValue(lift(UserToRole(roleCode.code, userId.id)))
      }.unit

    def listUsersWithRole(roleCode: RoleCode): QIO[List[User]] =
      run {
        query[User]
          .join(userToRoleSchema)
          .on((u, ur) => u.id == ur.userId && ur.roleId == lift(roleCode.code))
          .map { case (u, _) => u }
      }

    def findRoleByCode(roleCode: RoleCode): QIO[Option[Role]] =
      run(query[Role].filter(r => r.code == lift(roleCode.code))).map(_.headOption)

  }

  val live: ULayer[Service] =
    ZLayer.succeed(new ServiceImpl)
}