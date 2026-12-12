package example

import cats.effect.IO
import io.circe.Json
import io.circe.literal._
import munit.CatsEffectSuite
import org.http4s._
import org.http4s.circe._
import org.http4s.implicits._

import java.util.UUID

class RoutesSuite extends CatsEffectSuite {

  // A fresh, migrated in-memory database per test
  private val withApp = ResourceFunFixture(
    Db.transactor(DbConfig(url = s"jdbc:h2:mem:${UUID.randomUUID()}")).map(xa => new Routes(xa).httpApp)
  )

  private def call(app: HttpApp[IO], method: Method, uri: Uri): IO[(Status, Json)] =
    app.run(Request[IO](method, uri)).flatMap(r => r.as[Json].map(r.status -> _))

  private def get(app: HttpApp[IO], uri: Uri)  = call(app, Method.GET, uri)
  private def post(app: HttpApp[IO], uri: Uri) = call(app, Method.POST, uri)

  withApp.test("create and fetch videos") { app =>
    for {
      _   <- post(app, uri"/video/first").assertEquals(Status.Ok -> json"1")
      _   <- post(app, uri"/video/second").assertEquals(Status.Ok -> json"2")
      _   <- get(app, uri"/video").assertEquals(Status.Ok -> json"""[{"id":1,"name":"first"},{"id":2,"name":"second"}]""")
      _   <- get(app, uri"/video/2").assertEquals(Status.Ok -> json"""{"id":2,"name":"second"}""")
      res <- get(app, uri"/video/99")
    } yield assertEquals(res._1, Status.NotFound)
  }

  withApp.test("set, replace and clear a video's tags") { app =>
    for {
      _ <- post(app, uri"/video/clip")
      _ <- post(app, uri"/tag/a")
      _ <- post(app, uri"/tag/b")
      _ <- post(app, uri"/tag/c")
      _ <- post(app, uri"/video/tags/1?tags=1,3,3")
             .assertEquals(Status.Ok -> json"""[{"id":1,"name":"a"},{"id":3,"name":"c"}]""")
      _ <- post(app, uri"/video/tags/1?tags=2").assertEquals(Status.Ok -> json"""[{"id":2,"name":"b"}]""")
      _ <- get(app, uri"/video/tags/1").assertEquals(Status.Ok -> json"""[{"id":2,"name":"b"}]""")
      _ <- post(app, uri"/video/tags/1?tags=").assertEquals(Status.Ok -> json"[]")
      _ <- get(app, uri"/videotag").assertEquals(Status.Ok -> json"[]")
    } yield ()
  }

  withApp.test("bad requests get 4xx, not 500") { app =>
    for {
      _ <- post(app, uri"/video/clip")
      _ <- post(app, uri"/tag/a")
      _ <- post(app, uri"/video/tags/1?tags=1,x").map(_._1).assertEquals(Status.BadRequest)
      _ <- post(app, uri"/video/tags/1").map(_._1).assertEquals(Status.BadRequest)
      _ <- post(app, uri"/video/tags/1?tags=1,42").map(_._1).assertEquals(Status.BadRequest)
      _ <- post(app, uri"/video/tags/99?tags=1").map(_._1).assertEquals(Status.NotFound)
      _ <- post(app, uri"/videotag/99/1").map(_._1).assertEquals(Status.BadRequest)
      _ <- post(app, uri"/tag/a").map(_._1).assertEquals(Status.Conflict)
      _ <- post(app, uri"/videotag/1/1").map(_._1).assertEquals(Status.Ok)
      _ <- post(app, uri"/videotag/1/1").map(_._1).assertEquals(Status.Conflict)
    } yield ()
  }

  private def delete(app: HttpApp[IO], uri: Uri): IO[Status] =
    app.run(Request[IO](Method.DELETE, uri)).map(_.status)

  withApp.test("delete videos, tags and videotags; links cascade") { app =>
    for {
      _ <- post(app, uri"/video/a")
      _ <- post(app, uri"/video/b")
      _ <- post(app, uri"/tag/x")
      _ <- post(app, uri"/tag/y")
      _ <- post(app, uri"/video/tags/1?tags=1,2")  // videotags 1, 2
      _ <- post(app, uri"/video/tags/2?tags=1")    // videotag 3
      _ <- delete(app, uri"/videotag/1").assertEquals(Status.NoContent)
      _ <- delete(app, uri"/videotag/1").assertEquals(Status.NotFound)
      _ <- get(app, uri"/video/tags/1").assertEquals(Status.Ok -> json"""[{"id":2,"name":"y"}]""")
      // deleting a tag removes it from every video
      _ <- delete(app, uri"/tag/1").assertEquals(Status.NoContent)
      _ <- get(app, uri"/video/tags/2").assertEquals(Status.Ok -> json"[]")
      // deleting a video removes its links, leaves the tags alone
      _ <- delete(app, uri"/video/1").assertEquals(Status.NoContent)
      _ <- get(app, uri"/video/1").map(_._1).assertEquals(Status.NotFound)
      _ <- get(app, uri"/videotag").assertEquals(Status.Ok -> json"[]")
      _ <- get(app, uri"/tag").assertEquals(Status.Ok -> json"""[{"id":2,"name":"y"}]""")
      _ <- delete(app, uri"/video/99").assertEquals(Status.NotFound)
      _ <- delete(app, uri"/tag/99").assertEquals(Status.NotFound)
    } yield ()
  }

  withApp.test("serves the playground page") { app =>
    for {
      res  <- app.run(Request[IO](Method.GET, uri"/"))
      body <- res.as[String]
    } yield {
      assertEquals(res.status, Status.Ok)
      assert(res.contentType.exists(_.mediaType == MediaType.text.html))
      assert(body.contains("<title>"))
    }
  }

  test("parseIds") {
    assertEquals(Routes.parseIds("1, 2,3"), Right(List(1, 2, 3)))
    assertEquals(Routes.parseIds(""), Right(Nil))
    assertEquals(Routes.parseIds("1,x"), Left("x"))
  }
}
