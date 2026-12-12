package example

import cats.effect.{IO, Resource}
import com.zaxxer.hikari.HikariConfig
import doobie.hikari.HikariTransactor
import org.flywaydb.core.Flyway

final case class DbConfig(url: String, user: String = "sa", password: String = "", poolSize: Int = 10)

object Db {

  /** A pooled transactor over a migrated database. The pool is closed when the resource is released. */
  def transactor(cfg: DbConfig): Resource[IO, HikariTransactor[IO]] = {
    val hikari = new HikariConfig()
    hikari.setDriverClassName("org.h2.Driver")
    hikari.setJdbcUrl(cfg.url)
    hikari.setUsername(cfg.user)
    hikari.setPassword(cfg.password)
    hikari.setMaximumPoolSize(cfg.poolSize)

    for {
      xa <- HikariTransactor.fromHikariConfig[IO](hikari)
      _  <- Resource.eval(migrate(xa))
    } yield xa
  }

  private def migrate(xa: HikariTransactor[IO]): IO[Unit] =
    IO.blocking(Flyway.configure().dataSource(xa.kernel).load().migrate()).void
}
