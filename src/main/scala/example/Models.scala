package example

import io.circe.Codec
import io.circe.generic.semiauto.deriveCodec

final case class Video(id: Int, name: String)

object Video {
  implicit val codec: Codec[Video] = deriveCodec
}

final case class Tag(id: Int, name: String)

object Tag {
  implicit val codec: Codec[Tag] = deriveCodec
}

final case class VideoTag(id: Int, videoId: Int, tagId: Int)

object VideoTag {
  implicit val codec: Codec[VideoTag] = deriveCodec
}
