# 🎬 http4s-db-example

A small REST API for **videos** and their **tags**, built with a typed, purely functional Scala stack:

| Layer | Library |
| --- | --- |
| 🌐 **HTTP** | [http4s](https://http4s.org) with the Ember server |
| ⚡ **Effects** | [Cats Effect 3](https://typelevel.org/cats-effect/) |
| 🗄️ **Database** | [H2](https://h2database.com), migrated by [Flyway](https://flywaydb.org) |
| 🔎 **Queries** | [Quill](https://zio.dev/zio-quill/) compiled to SQL, run by [Doobie](https://typelevel.org/doobie/) |
| 🧾 **JSON** | [circe](https://circe.github.io/circe/) |
| 🧪 **Tests** | [MUnit](https://scalameta.org/munit/) + munit-cats-effect |

## 🚀 Quick start

You'll need a JDK (17 or newer) and [sbt](https://www.scala-sbt.org).

```bash
sbt run
```

Then open **<http://localhost:8080/>** 🎉

| Environment variable | Default | What it does |
| --- | --- | --- |
| `PORT` | `8080` | Port the server listens on |
| `DB_URL` | `jdbc:h2:./data/h2demodb;AUTO_SERVER=TRUE` | JDBC URL of the database |

For a throwaway database that disappears when the server stops:

```bash
DB_URL=jdbc:h2:mem:demo sbt run
```

## 🕹️ Playground

The root page is an interactive playground for the whole API, including the POSTs and DELETEs a browser can't easily send:

- ➕ create videos and tags
- 🏷️ tick checkboxes to set a video's tags
- 🗑️ delete any row
- 💻 send any request from the console, and see every request and response with its status and timing
- 🌙 switch between light and dark themes (the choice is remembered)

## 🗃️ Data model

```text
video                videotag                  tag
─────────            ──────────────            ─────────
id     PK  ◄──────── videoId  FK               id     PK
name                 tagId    FK ────────────► name   (unique)
                     (videoId, tagId) unique
```

Deleting a video or a tag also deletes its `videotag` links (`on delete cascade`).

## 📡 API

All responses are JSON, apart from the empty body of a `204`.

### 🎞️ Videos

| Method | Path | Does |
| --- | --- | --- |
| `GET` | `/video` | List all videos |
| `GET` | `/video/{id}` | Get one video |
| `POST` | `/video/{name}` | Create a video, returning its id |
| `DELETE` | `/video/{id}` | Delete a video and its tag links |
| `GET` | `/video/tags/{id}` | List a video's tags |
| `POST` | `/video/tags/{id}?tags=1,2,3` | Replace a video's tags, returning the new ones. `?tags=` (empty) removes them all |

### 🏷️ Tags

| Method | Path | Does |
| --- | --- | --- |
| `GET` | `/tag` | List all tags |
| `GET` | `/tag/{id}` | Get one tag |
| `POST` | `/tag/{name}` | Create a tag, returning its id |
| `DELETE` | `/tag/{id}` | Delete a tag, removing it from every video |

### 🔗 Video tags

The links between videos and tags. Usually it's easier to use `POST /video/tags/{id}?tags=…` instead.

| Method | Path | Does |
| --- | --- | --- |
| `GET` | `/videotag` | List all links |
| `GET` | `/videotag/{id}` | Get one link |
| `POST` | `/videotag/{videoId}/{tagId}` | Link a tag to a video, returning the link's id |
| `DELETE` | `/videotag/{id}` | Remove a link |

### 🚦 Status codes

| Code | Meaning |
| --- | --- |
| ✅ `200` | Success, with a JSON body |
| 🗑️ `204` | Deleted (no body) |
| ⚠️ `400` | Invalid input, or a reference to a video or tag that doesn't exist |
| 🔍 `404` | No such item |
| 💥 `409` | It would create a duplicate (a tag name, or a video/tag pair) |

Errors have a JSON body like `{"error": "not found"}`.

### 🧑‍💻 Try it with curl

```bash
curl -X POST localhost:8080/video/Intro                 # 1
curl -X POST localhost:8080/tag/funny                   # 1
curl -X POST localhost:8080/tag/cats                    # 2
curl -X POST "localhost:8080/video/tags/1?tags=1,2"     # [{"id":1,"name":"funny"},{"id":2,"name":"cats"}]
curl localhost:8080/video/1                             # {"id":1,"name":"Intro"}
curl -X DELETE localhost:8080/tag/1                     # 204, and "funny" is gone from video 1
```

## 🧪 Tests

```bash
sbt test
```

Each test gets a fresh, migrated in-memory database, and exercises the routes directly without starting a server.

## 📁 Project layout

```text
src/main/scala/example/
  MyMain.scala      🚪 entry point: starts the database and the server
  Routes.scala      🛣️ HTTP routes and error handling
  Repo.scala        🔎 database queries (Quill + Doobie)
  Db.scala          🗄️ connection pool and Flyway migration
  Models.scala      📦 case classes and their JSON codecs
src/main/resources/
  db/migration/     📜 Flyway SQL migrations
  static/           🕹️ the playground page
src/test/scala/     🧪 tests
```
