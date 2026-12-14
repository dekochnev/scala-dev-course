package ru.otus.module4.homework.dao.repository

import io.getquill.*
import io.getquill.context.ZioJdbc.*
import ru.otus.module4.homework.dao.entity.*
import ru.otus.module4.homework.db
import ru.otus.module4.homework.services.UserService.UserNotFound
import zio.*

inline given userMeta: SchemaMeta[User] =
  schemaMeta[User]("users")   // колонки строятся через Ctx по стратегии SnakeCase

inline given roleMeta: SchemaMeta[Role] =
  schemaMeta[Role]("roles")

inline given userToRoleMeta: SchemaMeta[UserToRole] =
  schemaMeta[UserToRole]("users_to_roles")

object UserRepository {
  import db.Ctx.*

  // кортеж, а не case class т.к. Quill декодирует его без дополнительного маппинга
  type UserWithRole = (User, Option[Role])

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
    // def listUsersWithRole(roleCode: RoleCode): QIO[List[User]]
    def findRoleByCode(roleCode: RoleCode): QIO[Option[Role]]
    def listUsersWithRoles(): QIO[List[UserWithRole]]
    def findByLastNameWithRoles(lastName: String): QIO[List[UserWithRole]]
    def listByRoleWithRoles(roleCode: RoleCode): QIO[List[UserWithRole]]
    def findUserWithRoles(userId: UserId): QIO[List[UserWithRole]]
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
            ZIO.fail(UserNotFound(user.id))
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

    /* // пока не используется
    def listUsersWithRole(roleCode: RoleCode): QIO[List[User]] =
      run {
        query[User]
          .join(userToRoleSchema)
          .on((u, ur) => u.id == ur.userId && ur.roleId == lift(roleCode.code))
          .map { case (u, _) => u }
      }*/

    def findRoleByCode(roleCode: RoleCode): QIO[Option[Role]] =
      run(query[Role].filter(r => r.code == lift(roleCode.code))).map(_.headOption)

    // Метод должен вернуть: пользователей, у которых есть роль X, и при этом все роли каждого из них.
    // Возвращаются все пары (User, Role) для тех пользователей, у которых роль X встречается хотя бы один раз.
    def listUsersWithRoles(): QIO[List[UserWithRole]] =
      run {
        query[User]
          .leftJoin(userToRoleSchema).on((u, ur) => u.id == ur.userId)
          .leftJoin(query[Role]).on { case ((u, ur), r) =>
            ur.map(_.roleId).exists(_ == r.code)
          }
          .map { case ((u, _), r) => (u, r) }
      }

    def findByLastNameWithRoles(lastName: String): QIO[List[UserWithRole]] =
      run {
        query[User]
          .filter(u => u.lastName == lift(lastName))
          .leftJoin(userToRoleSchema).on((u, ur) => u.id == ur.userId)
          .leftJoin(query[Role]).on { case ((u, ur), r) =>
            ur.map(_.roleId).exists(_ == r.code)
          }
          .map { case ((u, _), r) => (u, r) }
      }

    // Пользователи с заданной ролью + все их роли. Внутренних join'ов достаточно:
    // у каждого попавшего в выборку минимум одна роль уже есть (та самая).
    def listByRoleWithRoles(roleCode: RoleCode): QIO[List[UserWithRole]] =
      run {
        for {
          u <- query[User]
          urFl <- userToRoleSchema if urFl.userId == u.id && urFl.roleId == lift(roleCode.code)
          ur <- userToRoleSchema if ur.userId == u.id
          r <- query[Role] if r.code == ur.roleId
        } yield (u, r)
      }.map(_.map { case (u, r) => (u, Some(r): Option[Role]) })

    // Один пользователь + его роли одним запросом — для findWithRoles в сервисе
    def findUserWithRoles(userId: UserId): QIO[List[UserWithRole]] =
      run {
        query[User]
          .filter(u => u.id == lift(userId.id))
          .leftJoin(userToRoleSchema).on((u, ur) => u.id == ur.userId)
          .leftJoin(query[Role]).on { case ((u, ur), r) =>
            ur.map(_.roleId).exists(_ == r.code)
          }
          .map { case ((u, _), r) => (u, r) }
      }
      /* аналогичный SQL (должен сгенерироваться в результате)
      SELECT u.*, r.code
      FROM users u
      LEFT JOIN users_to_roles ur ON ur.user_id = u.id
      LEFT JOIN roles r ON ur.role_code = r.code
      WHERE u.id = ?
      * */
  }

  val live: ULayer[Service] =
    ZLayer.succeed(new ServiceImpl)
}