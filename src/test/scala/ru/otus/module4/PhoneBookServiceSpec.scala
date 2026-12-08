import ru.otus.module4.phoneBook.configuration.{Config, Configuration}
import ru.otus.module4.phoneBook.dao.repositories.{AddressRepository, PhoneRecordRepository}
import ru.otus.module4.phoneBook.db
import ru.otus.module4.phoneBook.db.{DataSource, LiquibaseService}
import ru.otus.module4.phoneBook.dto.PhoneRecordDTO
import ru.otus.module4.phoneBook.services.PhoneBookService
import ru.otus.module4.phoneBook.services.PhoneBookService.*
import zio.*
import zio.test.*
import zio.test.TestAspect.{sequential, withLiveRandom}

object PhoneBookServiceSpec extends ZIOSpecDefault {

  private def dto(phone: String) =
    PhoneRecordDTO(
      phone = phone,
      fio = "Сидоров Сидор",
      zipCode = "603000",
      address = "ул. Печёрская, 4"
    )

  // ЕДИНЫЙ слой подготовки: миграция + чистка.
  // Никаких >>>, никаких гонок. Порядок строго сверху вниз.
  private val prepareDb: ZLayer[PhoneBookService.Service & Config & DataSource, Throwable, Unit] =
    ZLayer.fromZIO {
      for {
        // 1. Сначала миграция (создаёт таблицы)
        _       <- LiquibaseService.migrate

        // 2. Потом получаем список всех записей (их пока нет, но это безопасно)
        records <- list()

        // 3. Удаляем всё, что нашли (на чистой базе это ничего, но на "грязной" — очистка)
        _       <- ZIO.foreachDiscard(records)(r => delete(r.id))
      } yield ()
    }

  private val testEnv: TaskLayer[PhoneBookService.Service & DataSource] =
    ZLayer.make[PhoneBookService.Service & DataSource](
      Configuration.live,          // даёт Config
      db.zioDS,                    // даёт DataSource
      PhoneRecordRepository.live,  // репозитории
      AddressRepository.live,
      PhoneBookService.live,       // сервис
      prepareDb                    // этот слой требует Config & DataSource & Service,
      // и make их все предоставит
    )

  override def spec: Spec[Any, Any] = suite("PhoneBookService")(
    test("create phone record") {
      val record = dto("+79001234569")
      for {
        id       <- insert(record)
        response <- find(record.phone)
      } yield assertTrue(
        response.id == id,
        response.phone == record.phone,
        response.fio == record.fio,
        response.zipCode == record.zipCode,
        response.address == record.address
      )
    },
    // ... остальные тесты без изменений ...
    test("find existing phone record") {
      val record = dto("+79001234570")
      for {
        _        <- insert(record)
        response <- find(record.phone)
      } yield assertTrue(response.phone == record.phone)
    },
    test("update phone record") {
      val record = dto("+79001234571")
      for {
        id       <- insert(record)
        _        <- update(id, record.copy(fio = "Иванов Иван"))
        response <- find(record.phone)
      } yield assertTrue(response.fio == "Иванов Иван", response.id == id)
    },
    test("delete phone record") {
      val record = dto("+79001234572")
      for {
        id      <- insert(record)
        _       <- delete(id)
        failure <- find(record.phone).flip
      } yield assertTrue(failure.isInstanceOf[PhoneRecordNotFound])
    },
    test("find missing phone record fails") {
      find("+70000000000").flip
        .map(f => assertTrue(f.isInstanceOf[PhoneRecordNotFound]))
    },
    test("list contains inserted record") {
      val record = dto("+79001234573")
      for {
        _    <- insert(record)
        list <- list()
      } yield assertTrue(list.exists(_.phone == record.phone))
    }
  ).provideLayerShared(testEnv) @@ sequential @@ withLiveRandom
}
