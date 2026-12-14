package ru.otus.module4.homework.dao.entity

case class Role(code: String, name: String)

case class User(
    id: String,
    firstName: String,
    lastName: String,
    age: Int
){
    def typedId: UserId = UserId(id)
}

case class UserToRole(roleId: String, userId: String)

case class RoleCode(code: String) extends AnyVal
case class UserId(id: String) extends AnyVal

/* Cущности и связи в SQL (resources/db/changelog-users.xml)

users                users_to_roles              roles
┌──────────────┐     ┌────────────────────┐      ┌────────────┐
│ id       PK  │◄────│ user_id      FK    │      │ code  PK   │
│ first_name   │     │ role_code    FK    │─────►│ name       │
│ last_name    │     └────────────────────┘      └────────────┘
│ age          │       (user_id, role_code) PK
└──────────────┘

* */