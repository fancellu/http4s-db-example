package example

import cats.effect.{IO, IOApp, Resource}
import com.comcast.ip4s._
import org.http4s.circe._
import org.http4s.dsl.io._
import org.http4s.ember.server.EmberServerBuilder
import org.http4s.server.middleware.{Logger => RequestLogger}
import org.typelevel.log4cats.slf4j.Slf4jLogger
import org.typelevel.log4cats.Logger

object MyMain extends IOApp.Simple {

  private implicit val logger: Logger[IO] = Slf4jLogger.getLogger[IO]

  private val dbConfig = DbConfig(url = sys.env.getOrElse("DB_URL", "jdbc:h2:./data/h2demodb;AUTO_SERVER=TRUE"))

  def run: IO[Unit] = {
    val server = for {
      xa <- Db.transactor(dbConfig)
      app = RequestLogger.httpApp(logHeaders = false, logBody = false)(new Routes(xa).httpApp)
      srv <- EmberServerBuilder
        .default[IO]
        .withHost(host"localhost")
        .withPort(sys.env.get("PORT").flatMap(Port.fromString).getOrElse(port"8080"))
        .withHttpApp(app)
        .withErrorHandler { case t =>
          // details go to the log, never to the client
          logger.error(t)("Unhandled error") *> InternalServerError(Routes.error("internal server error"))
        }
        .build
      _ <- Resource.eval(logger.info(s"Server started at ${srv.baseUri}"))
    } yield ()

    server.useForever
  }
}
