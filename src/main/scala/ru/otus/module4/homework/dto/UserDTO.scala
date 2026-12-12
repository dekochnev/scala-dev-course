package ru.otus.module4.homework
package dto

import io.circe.*
import io.circe.generic.semiauto.*
import ru.otus.module4.homework.dao.entity.{Role, User}
import ru.otus.module4.homework.dto.UserResponse.RoleResponse

// уровень сервиса

// Пользователь с набором его ролей. Форма, требуемая тестами UserServiceSpec.
final case class UserDTO(user: User, roles: Set[Role])

object UserDTO {
  implicit val roleCodec: Codec[Role] = deriveCodec
  implicit val userCodec: Codec[User] = deriveCodec
  implicit val decoder: Decoder[UserDTO] = deriveDecoder
  implicit val encoder: Encoder[UserDTO] = deriveEncoder
}

// request-формы для API

// Создание пользователя: id генерируется в API-слое, поэтому в теле его нет
final case class UserCreateRequest(firstName: String, lastName: String, age: Int)

object UserCreateRequest {
  implicit val decoder: Decoder[UserCreateRequest] = deriveDecoder

  def toEntity(id: String, req: UserCreateRequest): User =
    User(id, req.firstName, req.lastName, req.age)
}

// Обновление пользователя: те же поля, id приходит из URL
final case class UserUpdateRequest(firstName: String, lastName: String, age: Int)

object UserUpdateRequest {
  implicit val decoder: Decoder[UserUpdateRequest] = deriveDecoder

  def toEntity(id: String, req: UserUpdateRequest): User =
    User(id, req.firstName, req.lastName, req.age)
}

// Назначение роли пользователю.
final case class AssignRoleRequest(roleCode: String)

object AssignRoleRequest {
  implicit val decoder: Decoder[AssignRoleRequest] = deriveDecoder
}

// response-формы для API

// Ответ API: плоская форма пользователя с ролями
final case class UserResponse(
                               id:        String,
                               firstName: String,
                               lastName:  String,
                               age:       Int,
                               roles:     Set[RoleResponse]
                             )

object UserResponse {

  final case class RoleResponse(code: String, name: String)

  object RoleResponse {
    implicit val encoder: Encoder[RoleResponse] = deriveEncoder
  }

  implicit val encoder: Encoder[UserResponse] = deriveEncoder

  // Сборка из сущности и набора ролей.
  def from(user: User, roles: Set[Role]): UserResponse =
    UserResponse(
      user.id,
      user.firstName,
      user.lastName,
      user.age,
      roles.map(r => RoleResponse(r.code, r.name))
    )

  // Мостик от DTO сервиса к транспортной форме
  def from(dto: UserDTO): UserResponse =
    from(dto.user, dto.roles)
}
