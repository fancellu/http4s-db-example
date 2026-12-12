name := "http4s-db-example"

version := "0.3"

scalaVersion := "2.13.18"

scalacOptions ++= Seq("-deprecation", "-feature", "-Wunused:imports,privates,locals")

val http4sVersion = "0.23.39"
val circeVersion  = "0.14.17"
// Pinned to the version quill-doobie 4.8.5 is built against; newer RCs are binary-incompatible with it
val doobieVersion = "1.0.0-RC5"

libraryDependencies ++= Seq(
  "org.http4s"     %% "http4s-ember-server" % http4sVersion,
  "org.http4s"     %% "http4s-dsl"          % http4sVersion,
  "org.http4s"     %% "http4s-circe"        % http4sVersion,
  "io.circe"       %% "circe-generic"       % circeVersion,
  "org.typelevel"  %% "log4cats-slf4j"      % "2.8.0",
  "ch.qos.logback"  % "logback-classic"     % "1.6.8",
  "org.tpolecat"   %% "doobie-core"         % doobieVersion,
  "org.tpolecat"   %% "doobie-hikari"       % doobieVersion,
  "io.getquill"    %% "quill-doobie"        % "4.8.5",
  "com.h2database"  % "h2"                  % "2.5.252",
  "org.flywaydb"    % "flyway-core"         % "13.14.0",
  "io.circe"       %% "circe-literal"       % circeVersion % Test,
  "org.scalameta"  %% "munit"               % "1.3.6" % Test,
  "org.typelevel"  %% "munit-cats-effect"   % "2.2.1" % Test
)

// Run in a forked JVM so Ctrl-C shuts the server down cleanly and releases the DB pool
Compile / run / fork := true
