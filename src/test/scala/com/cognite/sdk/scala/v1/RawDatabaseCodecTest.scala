// Copyright 2020 Cognite AS
// SPDX-License-Identifier: Apache-2.0

package com.cognite.sdk.scala.v1

import com.cognite.sdk.scala.common.Items
import com.cognite.sdk.scala.v1.resources.RawDatabases._
import io.circe.Json
import io.circe.parser.parse
import io.circe.syntax._
import org.scalatest.flatspec.AnyFlatSpec
import org.scalatest.matchers.should.Matchers

@SuppressWarnings(Array("org.wartremover.warts.NonUnitStatements"))
class RawDatabaseCodecTest extends AnyFlatSpec with Matchers {
  private def json(s: String): Json = parse(s).getOrElse(Json.Null)

  it should "leave out the data domain when there is none" in {
    Items(Seq(RawDatabase("db1"))).asJson shouldBe json("""{"items": [{"name": "db1"}]}""")
  }

  it should "write the data domain when there is one" in {
    RawDatabase("db1", Some("sales")).asJson shouldBe
      json("""{"name": "db1", "dataDomainExternalId": "sales"}""")
  }

  it should "read a database with and without a data domain" in {
    json("""{"name": "db1", "createdTime": 1, "dataDomainExternalId": "sales"}""")
      .as[RawDatabase] shouldBe Right(RawDatabase("db1", Some("sales")))
    json("""{"name": "db2"}""").as[RawDatabase] shouldBe Right(RawDatabase("db2"))
  }

  it should "not send UNGOVERNED back when a database that was read is created" in {
    RawDatabase("db1", Some("UNGOVERNED")).toCreate shouldBe RawDatabase("db1")
    RawDatabase("db1", Some("sales")).toCreate shouldBe RawDatabase("db1", Some("sales"))
  }

  it should "write an update of the data domain in the standard update shape" in {
    Items(Seq(RawDatabaseUpdate("db1", "sales"))).asJson shouldBe json(
      """{"items": [{"name": "db1", "update": {"dataDomainExternalId": {"set": "sales"}}}]}"""
    )
  }
}
