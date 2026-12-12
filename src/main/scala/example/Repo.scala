package example

import cats.syntax.all._
import doobie.ConnectionIO
import doobie.free.connection.{pure => cioPure, unit => cioUnit}
import io.getquill.UpperCase
import io.getquill.doobie.DoobieContext

/** All database access, as doobie ConnectionIO programs built with Quill. */
object Repo {

  private val dc = new DoobieContext.H2(UpperCase)
  import dc._

  // Videos

  def allVideos: ConnectionIO[List[Video]] =
    run(query[Video].sortBy(_.id))

  def video(id: Int): ConnectionIO[Option[Video]] =
    run(query[Video].filter(_.id == lift(id))).map(_.headOption)

  def createVideo(name: String): ConnectionIO[Int] =
    run(query[Video].insert(_.name -> lift(name)).returningGenerated(_.id))

  /** Also removes its videotags (on delete cascade). Returns rows deleted. */
  def deleteVideo(id: Int): ConnectionIO[Long] =
    run(query[Video].filter(_.id == lift(id)).delete)

  def tagsForVideo(videoId: Int): ConnectionIO[List[Tag]] =
    run(
      query[VideoTag]
        .join(query[Tag])
        .on(_.tagId == _.id)
        .filter(_._1.videoId == lift(videoId))
        .map(_._2)
        .sortBy(_.id)
    )

  /** Replaces a video's tags in one transaction. None if the video doesn't exist. */
  def setVideoTags(videoId: Int, tagIds: List[Int]): ConnectionIO[Option[List[Tag]]] =
    video(videoId).flatMap {
      case None => cioPure(None)
      case Some(_) =>
        val rows = tagIds.distinct.map(VideoTag(0, videoId, _))
        for {
          _ <- run(query[VideoTag].filter(_.videoId == lift(videoId)).delete)
          _ <- if (rows.isEmpty) cioUnit
               else run(liftQuery(rows).foreach(vt => query[VideoTag].insert(_.videoId -> vt.videoId, _.tagId -> vt.tagId))).void
          tags <- tagsForVideo(videoId)
        } yield Some(tags)
    }

  // Tags

  def allTags: ConnectionIO[List[Tag]] =
    run(query[Tag].sortBy(_.id))

  def tag(id: Int): ConnectionIO[Option[Tag]] =
    run(query[Tag].filter(_.id == lift(id))).map(_.headOption)

  def createTag(name: String): ConnectionIO[Int] =
    run(query[Tag].insert(_.name -> lift(name)).returningGenerated(_.id))

  /** Also removes its videotags (on delete cascade). Returns rows deleted. */
  def deleteTag(id: Int): ConnectionIO[Long] =
    run(query[Tag].filter(_.id == lift(id)).delete)

  // VideoTags

  def allVideoTags: ConnectionIO[List[VideoTag]] =
    run(query[VideoTag].sortBy(_.id))

  def videoTag(id: Int): ConnectionIO[Option[VideoTag]] =
    run(query[VideoTag].filter(_.id == lift(id))).map(_.headOption)

  def createVideoTag(videoId: Int, tagId: Int): ConnectionIO[Int] =
    run(query[VideoTag].insert(_.videoId -> lift(videoId), _.tagId -> lift(tagId)).returningGenerated(_.id))

  def deleteVideoTag(id: Int): ConnectionIO[Long] =
    run(query[VideoTag].filter(_.id == lift(id)).delete)
}
