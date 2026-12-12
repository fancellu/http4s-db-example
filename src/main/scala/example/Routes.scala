package example

import cats.data.{Kleisli, OptionT}
import cats.effect.IO
import cats.syntax.all._
import doobie.ConnectionIO
import doobie.implicits._
import doobie.util.transactor.Transactor
import io.circe.{Encoder, Json}
import io.circe.syntax._
import org.http4s._
import org.http4s.circe._
import org.http4s.dsl.io._

import java.sql.SQLException

final class Routes(xa: Transactor[IO]) {

  private def db[A](program: ConnectionIO[A]): IO[A] = program.transact(xa)

  private val videos = HttpRoutes.of[IO] {
    case GET -> Root / "video" =>
      db(Repo.allVideos).flatMap(okJson(_))

    case GET -> Root / "video" / IntVar(id) =>
      db(Repo.video(id)).flatMap(foundOr404(_))

    case GET -> Root / "video" / "tags" / IntVar(id) =>
      db(Repo.tagsForVideo(id)).flatMap(okJson(_))

    case req @ POST -> Root / "video" / "tags" / IntVar(id) =>
      req.params.get("tags") match {
        case None => badRequest("missing 'tags' query parameter")
        case Some(raw) =>
          Routes.parseIds(raw) match {
            case Left(bad) => badRequest(s"invalid tag id '$bad'")
            case Right(ids) => db(Repo.setVideoTags(id, ids)).flatMap(foundOr404(_))
          }
      }

    case POST -> Root / "video" / name if name != "tags" =>
      db(Repo.createVideo(name)).flatMap(okJson(_))

    case DELETE -> Root / "video" / IntVar(id) =>
      db(Repo.deleteVideo(id)).flatMap(deletedOr404)
  }

  private val tags = HttpRoutes.of[IO] {
    case GET -> Root / "tag" =>
      db(Repo.allTags).flatMap(okJson(_))

    case GET -> Root / "tag" / IntVar(id) =>
      db(Repo.tag(id)).flatMap(foundOr404(_))

    case POST -> Root / "tag" / name =>
      db(Repo.createTag(name)).flatMap(okJson(_))

    case DELETE -> Root / "tag" / IntVar(id) =>
      db(Repo.deleteTag(id)).flatMap(deletedOr404)
  }

  private val videoTags = HttpRoutes.of[IO] {
    case GET -> Root / "videotag" =>
      db(Repo.allVideoTags).flatMap(okJson(_))

    case GET -> Root / "videotag" / IntVar(id) =>
      db(Repo.videoTag(id)).flatMap(foundOr404(_))

    case POST -> Root / "videotag" / IntVar(videoId) / IntVar(tagId) =>
      db(Repo.createVideoTag(videoId, tagId)).flatMap(okJson(_))

    case DELETE -> Root / "videotag" / IntVar(id) =>
      db(Repo.deleteVideoTag(id)).flatMap(deletedOr404)
  }

  /** A small page for trying out the API from a browser. */
  private val playground = HttpRoutes.of[IO] {
    case req @ GET -> (Root | Root / "index.html") =>
      StaticFile.fromResource[IO]("/static/index.html", Some(req)).getOrElseF(NotFound())
  }

  val httpApp: HttpApp[IO] = Routes.constraintErrors(playground <+> videos <+> tags <+> videoTags).orNotFound

  private def okJson[A: Encoder](a: A): IO[Response[IO]] = Ok(a.asJson)

  private def foundOr404[A: Encoder](a: Option[A]): IO[Response[IO]] =
    a.fold(NotFound(Routes.error("not found")))(okJson(_))

  private def deletedOr404(rows: Long): IO[Response[IO]] =
    if (rows > 0) NoContent() else NotFound(Routes.error("not found"))

  private def badRequest(msg: String): IO[Response[IO]] = BadRequest(Routes.error(msg))
}

object Routes {

  def error(msg: String): Json = Json.obj("error" -> msg.asJson)

  /** "1,2, 3" => Right(List(1,2,3)); "" => Right(Nil); "1,x" => Left("x") */
  def parseIds(raw: String): Either[String, List[Int]] =
    raw.split(',').toList.map(_.trim).filter(_.nonEmpty).traverse(s => s.toIntOption.toRight(s))

  private val UniqueViolation = Set("23505")
  private val ForeignKeyViolation = Set("23503", "23506")

  private def sqlStates(e: SQLException): List[String] =
    Iterator.iterate(e)(_.getNextException).takeWhile(_ != null).map(_.getSQLState).filter(_ != null).toList

  /** Turns integrity-constraint violations into client errors, not 500s. */
  def constraintErrors(routes: HttpRoutes[IO]): HttpRoutes[IO] = Kleisli { req =>
    OptionT(routes(req).value.recoverWith {
      case e: SQLException if sqlStates(e).exists(UniqueViolation) =>
        Conflict(error("already exists")).map(Option(_))
      case e: SQLException if sqlStates(e).exists(ForeignKeyViolation) =>
        BadRequest(error("unknown video or tag id")).map(Option(_))
    })
  }
}
