// Copyright 2020 Cognite AS
// SPDX-License-Identifier: Apache-2.0

package com.cognite.sdk.scala.v1

import cats.effect.IO
import cats.effect.unsafe.implicits.global
import com.cognite.sdk.scala.common.{BearerTokenAuth, Items}
import io.circe.Json
import natchez.Trace
import io.circe.parser.parse
import org.scalatest.flatspec.AnyFlatSpec
import org.scalatest.matchers.should.Matchers
import sttp.client3.{Response, StringBody}
import sttp.client3.asynchttpclient.cats.AsyncHttpClientCatsBackend
import sttp.model.{Header, Method, StatusCode}

private final case class Sent(
    method: Method,
    path: Seq[String],
    query: Map[String, String],
    body: Json
)

// The requests of the data domain calls, against a stub backend that records them.
@SuppressWarnings(
  Array(
    "org.wartremover.warts.IterableOps",
    "org.wartremover.warts.NonUnitStatements",
    "org.wartremover.warts.Var"
  )
)
class RawDataDomainRequestTest extends AnyFlatSpec with Matchers {
  implicit val trace: Trace[IO] = natchez.Trace.Implicits.noop

  private def json(s: String): Json = parse(s).getOrElse(Json.Null)

  // A client whose backend answers every request with response, and records what was sent.
  private def clientAnswering(response: String): (GenericClient[IO], () => Seq[Sent]) = {
    var sent = Vector.empty[Sent]
    val backend = AsyncHttpClientCatsBackend
      .stub[IO]
      .whenAnyRequest
      .thenRespondF { req =>
        IO {
          val body = req.body match {
            case StringBody(s, _, _) => json(s)
            case _ => Json.Null
          }
          sent = sent :+ Sent(req.method, req.uri.path, req.uri.paramsMap, body)
          Response(
            response,
            StatusCode.Ok,
            "OK",
            Seq(Header("content-type", "application/json; charset=utf-8"))
          )
        }
      }
    val client = new GenericClient[IO](
      "scala-sdk-test",
      "project",
      "https://www.cognite.com/nowhereatall",
      BearerTokenAuth("irrelevant"),
      sttpBackend = backend
    )
    (client, () => sent)
  }

  "RawDatabases.update" should "post the new data domain to /raw/dbs/update and return the databases" in {
    val (client, sent) =
      clientAnswering("""{"items": [{"name": "db1", "dataDomainExternalId": "sales"}]}""")
    client.rawDatabases.update(Seq(RawDatabaseUpdate("db1", "sales"))).unsafeRunSync() shouldBe
      Seq(RawDatabase("db1", Some("sales")))
    val request = sent().head
    request.method shouldBe Method.POST
    request.path.takeRight(3) shouldBe Seq("raw", "dbs", "update")
    request.body shouldBe json(
      """{"items": [{"name": "db1", "update": {"dataDomainExternalId": {"set": "sales"}}}]}"""
    )
  }

  "RawDatabases.filterByDataDomains" should "send the data domains as a comma separated list" in {
    val (client, sent) =
      clientAnswering("""{"items": [{"name": "db1", "dataDomainExternalId": "sales"}]}""")
    client.rawDatabases
      .filterByDataDomains(Seq("sales", "UNGOVERNED"))
      .compile
      .toList
      .unsafeRunSync() shouldBe List(RawDatabase("db1", Some("sales")))
    val request = sent().head
    request.method shouldBe Method.GET
    request.path.takeRight(2) shouldBe Seq("raw", "dbs")
    request.query.get("dataDomainExternalIds") shouldBe Some("sales,UNGOVERNED")
  }

  it should "list nothing, and make no request, without data domains" in {
    val (client, sent) = clientAnswering("""{"items": []}""")
    client.rawDatabases.filterByDataDomains(Seq.empty).compile.toList.unsafeRunSync() shouldBe Nil
    sent() shouldBe Nil
  }

  "RawRows.createItems with a data domain" should "send it next to the items, with ensureParent" in {
    val (client, sent) = clientAnswering("{}")
    val row = RawRow("k", Map("c" -> Json.fromInt(1)))
    client
      .rawRows("db1", "table1")
      .createItems(Items(Seq(row)), ensureParent = true, Some("sales"))
      .unsafeRunSync()
    val request = sent().head
    request.method shouldBe Method.POST
    request.path.takeRight(5) shouldBe Seq("dbs", "db1", "tables", "table1", "rows")
    request.query.get("ensureParent") shouldBe Some("true")
    request.body.hcursor.downField("dataDomainExternalId").as[String] shouldBe Right("sales")
    request.body.hcursor.downField("items").as[Seq[Json]].map(_.size) shouldBe Right(1)
  }

  it should "leave the data domain out when there is none" in {
    val (client, sent) = clientAnswering("{}")
    val row = RawRow("k", Map("c" -> Json.fromInt(1)))
    client
      .rawRows("db1", "table1")
      .createItems(Items(Seq(row)), ensureParent = true, None)
      .unsafeRunSync()
    sent().head.body.hcursor.downField("dataDomainExternalId").succeeded shouldBe false
  }

  "RawTables.createItems with ensureParent" should "send the data domain next to the items" in {
    val (client, sent) = clientAnswering("""{"items": [{"name": "table1"}]}""")
    client
      .rawTables("db1")
      .createItems(Items(Seq(RawTable("table1"))), ensureParent = true, Some("sales"))
      .unsafeRunSync() shouldBe Seq(RawTable("table1"))
    val request = sent().head
    request.method shouldBe Method.POST
    request.path.takeRight(3) shouldBe Seq("dbs", "db1", "tables")
    request.query.get("ensureParent") shouldBe Some("true")
    request.body shouldBe json(
      """{"items": [{"name": "table1"}], "dataDomainExternalId": "sales"}"""
    )
  }

  it should "leave the data domain out when there is none" in {
    val (client, sent) = clientAnswering("""{"items": [{"name": "table1"}]}""")
    client
      .rawTables("db1")
      .createItems(Items(Seq(RawTable("table1"))), ensureParent = true)
      .unsafeRunSync()
    sent().head.body shouldBe json("""{"items": [{"name": "table1"}]}""")
  }

  it should "send ensureParent=false when asked not to" in {
    val (client, sent) = clientAnswering("""{"items": [{"name": "table1"}]}""")
    client
      .rawTables("db1")
      .createItems(Items(Seq(RawTable("table1"))), ensureParent = false)
      .unsafeRunSync()
    sent().head.query.get("ensureParent") shouldBe Some("false")
  }
}
