package ru.otus.module4.homework
package services

import ru.otus.module4.homework.dao.entity.{Role, RoleCode, User, UserId}
import ru.otus.module4.homework.dao.repository.UserRepository
import ru.otus.module4.homework.db.DataSource
import ru.otus.module4.homework.dto.UserDTO
import zio.*

import java.sql.SQLException

object UserService {

  final case class UserNotFound(id: String)
    extends SQLException(s"User with id=$id not found")

  type UserService = Service

  trait Service {
    def create(user: User): ZIO[DataSource, Throwable, User]
    def createUsers(users: List[User]): ZIO[DataSource, Throwable, List[User]]
    def find(id: String): ZIO[DataSource, Throwable, Option[User]]
    def list(): ZIO[DataSource, Throwable, List[User]]
    def update(user: User): ZIO[DataSource, Throwable, Unit]
    def delete(user: User): ZIO[DataSource, Throwable, Long]
    def findByLastName(lastName: String): ZIO[DataSource, Throwable, List[UserDTO]]
    def addUserWithRole(user: User, roleCode: RoleCode): ZIO[DataSource, Throwable, Unit]
    def listUsersDTO(): ZIO[DataSource, Throwable, List[UserDTO]]
    def listUsersWithRole(roleCode: RoleCode): ZIO[DataSource, Throwable, List[UserDTO]]

    def findWithRoles(id: String): ZIO[DataSource, Throwable, Option[UserDTO]]
    def assignRole(id: String, roleCode: RoleCode): ZIO[DataSource, Throwable, Unit]
  }

  // аксессоры для API-слоя — DataSource в требованиях
  def create(user: User): ZIO[UserService & DataSource, Throwable, User] =
    ZIO.serviceWithZIO[UserService](_.create(user))

  def createUsers(users: List[User]): ZIO[UserService & DataSource, Throwable, List[User]] =
    ZIO.serviceWithZIO[UserService](_.createUsers(users))

  def find(id: String): ZIO[UserService & DataSource, Throwable, Option[User]] =
    ZIO.serviceWithZIO[UserService](_.find(id))

  def list(): ZIO[UserService & DataSource, Throwable, List[User]] =
    ZIO.serviceWithZIO[UserService](_.list())

  def update(user: User): ZIO[UserService & DataSource, Throwable, Unit] =
    ZIO.serviceWithZIO[UserService](_.update(user))

  def delete(user: User): ZIO[UserService & DataSource, Throwable, Long] =
    ZIO.serviceWithZIO[UserService](_.delete(user))

  def findByLastName(lastName: String): ZIO[UserService & DataSource, Throwable, List[UserDTO]] =
    ZIO.serviceWithZIO[UserService](_.findByLastName(lastName))

  def addUserWithRole(
                       user: User,
                       roleCode: RoleCode
                     ): ZIO[UserService & DataSource, Throwable, Unit] =
    ZIO.serviceWithZIO[UserService](_.addUserWithRole(user, roleCode))

  def listUsersDTO(): ZIO[UserService & DataSource, Throwable, List[UserDTO]] =
    ZIO.serviceWithZIO[UserService](_.listUsersDTO())

  def listUsersWithRole(roleCode: RoleCode): ZIO[UserService & DataSource, Throwable, List[UserDTO]] =
    ZIO.serviceWithZIO[UserService](_.listUsersWithRole(roleCode))

  def findWithRoles(id: String): ZIO[UserService & DataSource, Throwable, Option[UserDTO]] =
    ZIO.serviceWithZIO[UserService](_.findWithRoles(id))

  def assignRole(id: String, roleCode: RoleCode): ZIO[UserService & DataSource, Throwable, Unit] =
    ZIO.serviceWithZIO[UserService](_.assignRole(id, roleCode))


  final class ServiceImpl(userRepo: UserRepository.Service) extends Service {

    private val ctx = db.Ctx

    override def create(user: User): ZIO[DataSource, Throwable, User] =
      userRepo.createUser(user)

    override def createUsers(users: List[User]): ZIO[DataSource, Throwable, List[User]] =
      userRepo.createUsers(users)

    override def find(id: String): ZIO[DataSource, Throwable, Option[User]] =
      userRepo.findUser(UserId(id))

    override def list(): ZIO[DataSource, Throwable, List[User]] =
      userRepo.list()

    override def update(user: User): ZIO[DataSource, Throwable, Unit] =
      userRepo.updateUser(user)

    override def delete(user: User): ZIO[DataSource, Throwable, Long] =
      userRepo.deleteUser(user).as(1L)

    /*override def findByLastName(lastName: String): ZIO[DataSource, Throwable, List[UserDTO]] =
      for {
        users <- userRepo.findByLastName(lastName)
        dtos  <- ZIO.foreach(users) { u =>
          userRepo.userRoles(u.typedId).map(roles => UserDTO(u, roles.toSet))
        }
      } yield dtos*/

    // addUserWithRole создаёт пользователя сам: отдельный createUsers перед ним не нужен и пользователь не должен существовать
    override def addUserWithRole(
                                  user: User,
                                  roleCode: RoleCode
                                ): ZIO[DataSource, Throwable, Unit] = {
      // Транзакция обеспечит атомарность составной операции: если вставка пользователя прошла, а привязка роли упала,
      // то вся транзакция откатится (ROLLBACK), в базе не останется пользователя без роли.
      //  - все операции внутри блока ctx.transaction выполняются на одном потоке
      //  - не тянуть внутрь долгих внешних вызовов (HTTP-запросы, sleep)
      ctx.transaction {
        for {
          _ <- userRepo.createUser(user)
          _ <- userRepo.insertRoleToUser(roleCode, user.typedId)
        } yield ()
      }
    }

    /*override def listUsersDTO(): ZIO[DataSource, Throwable, List[UserDTO]] =
      for {
        users <- userRepo.list()
        dtos  <- ZIO.foreach(users) { u =>
          userRepo.userRoles(u.typedId).map(roles => UserDTO(u, roles.toSet))
        }
      } yield dtos*/

/*    override def listUsersWithRole(
                                    roleCode: RoleCode
                                  ): ZIO[DataSource, Throwable, List[UserDTO]] =
      for {
        users <- userRepo.listUsersWithRole(roleCode)
        dtos  <- ZIO.foreach(users) { u =>
          userRepo.userRoles(u.typedId).map(roles => UserDTO(u, roles.toSet))
        }
      } yield dtos*/

    /*def findWithRoles(id: String): ZIO[DataSource, Throwable, Option[UserDTO]] =
      for {
        maybeUser <- userRepo.findUser(UserId(id))
        roles     <- maybeUser match {
          case Some(u) => userRepo.userRoles(u.typedId).map(_.toSet)
          case None    => ZIO.succeed(Set.empty[Role])
        }
      } yield maybeUser.map(UserDTO(_, roles))*/

    def assignRole(id: String, roleCode: RoleCode): ZIO[DataSource, Throwable, Unit] =
      userRepo.insertRoleToUser(roleCode, UserId(id))

    // Группировка строк "пользователь + роль" в DTO. LinkedHashMap сохраняет порядок.
    private def groupByUser(rows: List[(User, Option[Role])]): List[UserDTO] = {
      // здесь локальная мутация не нарушает ссылочной прозрачности
      val acc = scala.collection.mutable.LinkedHashMap.empty[UserId, (User, Set[Role])]
      rows.foreach { case (u, roleOpt) =>
        val (_, roles) = acc.getOrElse(u.typedId, (u, Set.empty[Role]))
        acc(u.typedId) = (u, roleOpt.fold(roles)(roles + _))
      }
      // берём значения словаря (каждый юзер ровно один раз) и заворачиваем в DTO
      acc.values.toList.map { case (u, roles) => UserDTO(u, roles) }
    }
    /*   На входе:                На выходе:
       (Иванов, Some(Admin))    UserDTO(Иванов, Set(Admin, User))
       (Иванов, Some(User))     UserDTO(Петров, Set())
       (Петров, None)
    */

    override def listUsersDTO(): ZIO[DataSource, Throwable, List[UserDTO]] =
      userRepo.listUsersWithRoles().map(groupByUser)

    override def findByLastName(lastName: String): ZIO[DataSource, Throwable, List[UserDTO]] =
      userRepo.findByLastNameWithRoles(lastName).map(groupByUser)

    override def listUsersWithRole(roleCode: RoleCode): ZIO[DataSource, Throwable, List[UserDTO]] =
      userRepo.listByRoleWithRoles(roleCode).map(groupByUser)

    override def findWithRoles(id: String): ZIO[DataSource, Throwable, Option[UserDTO]] =
      userRepo.findUserWithRoles(UserId(id)).map { rows =>
        rows.headOption.map { case (u, _) => UserDTO(u, rows.flatMap(_._2).toSet) }
      }
  }

  val live: ZLayer[UserRepository.Service, Nothing, ServiceImpl] =
    ZLayer.fromZIO {
      ZIO.service[UserRepository.Service].map(new ServiceImpl(_))
    }

}
