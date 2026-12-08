package ru.otus.module4.phoneBook

import io.circe._
import io.circe.generic.semiauto._
import ru.otus.module4.phoneBook.dao.entities.{Address, PhoneRecord}

package object dto {

    final case class PhoneRecordDTO(phone: String, fio: String, zipCode: String, address: String)

    object PhoneRecordDTO {
        implicit val decoder: Decoder[PhoneRecordDTO] = deriveDecoder
        implicit val encoder: Encoder[PhoneRecordDTO] = deriveEncoder

        def from(phoneRecord: PhoneRecord, address: Option[Address]): PhoneRecordDTO = {
            val a = address.getOrElse(Address("", "", ""))
            PhoneRecordDTO(
                phoneRecord.phone,
                phoneRecord.fio,
                a.zipCode,
                a.streetAddress
            )
        }
    }

    final case class PhoneRecordResponse(
                                          id: String,
                                          phone: String,
                                          fio: String,
                                          zipCode: String,
                                          address: String
                                        )

    object PhoneRecordResponse {
        implicit val encoder: Encoder[PhoneRecordResponse] = deriveEncoder
    }
}
