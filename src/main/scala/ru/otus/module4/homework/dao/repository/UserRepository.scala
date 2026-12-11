package ru.otus.module4.homework.dao.repository

import io.getquill.*
import io.getquill.context.ZioJdbc.*
import ru.otus.module4.homework.dao.entity.*
import ru.otus.module4.homework.db
import zio.*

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

    override def findUser(userId: UserId): QIO[Option[User]] =
      run(query[User].filter(u => u.id == lift(userId.id))).map(_.headOption)

    override def createUser(user: User): QIO[User] =
      run(query[User].insertValue(lift(user))).map(_ => user)

    override def createUsers(users: List[User]): QIO[List[User]] =
      run(liftQuery(users).foreach(u => query[User].insertValue(u))).map(_ => users)

    override def updateUser(user: User): QIO[Unit] =
      run(query[User].filter(u => u.id == lift(user.id)).updateValue(lift(user))).unit

    override def deleteUser(user: User): QIO[Unit] =
      run(query[User].filter(u => u.id == lift(user.id)).delete).unit

    override def findByLastName(lastName: String): QIO[List[User]] =
      run(query[User].filter(u => u.lastName == lift(lastName)))

    override def list(): QIO[List[User]] =
      run(query[User])

    override def userRoles(userId: UserId): QIO[List[Role]] =
      run {
        for {
          utr <- query[UserToRole] if utr.userId == lift(userId.id)
          role <- query[Role] if role.code == utr.roleId
        } yield role
      }

    override def insertRoleToUser(roleCode: RoleCode, userId: UserId): QIO[Unit] =
      run {
        query[UserToRole].insertValue(
          UserToRole(roleId = lift(roleCode.code), userId = lift(userId.id))
        )
      }.unit

    override def listUsersWithRole(roleCode: RoleCode): QIO[List[User]] =
      run {
        for {
          role <- query[Role] if role.code == lift(roleCode.code)
          utr <- query[UserToRole] if utr.roleId == role.code
          user <- query[User] if user.id == utr.userId
        } yield user
      }

    override def findRoleByCode(roleCode: RoleCode): QIO[Option[Role]] =
      run(query[Role].filter(r => r.code == lift(roleCode.code))).map(_.headOption)
  }

  val live: ULayer[Service] =
    ZLayer.succeed(new ServiceImpl)
}