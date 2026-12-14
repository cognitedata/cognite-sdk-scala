// Copyright 2020 Cognite AS
// SPDX-License-Identifier: Apache-2.0

package com.cognite.sdk.scala.v1

import cats.implicits.catsSyntaxEq
import java.time.Instant
import com.cognite.sdk.scala.common.{ToCreate, WithId}
import io.circe.Json

// dataDomainExternalId is the data domain the database is in (alpha). UNGOVERNED is the default data
// domain: it is what is read for a database that was created without one. On a database to create,
// None creates the database in the UNGOVERNED data domain.
final case class RawDatabase(name: String, dataDomainExternalId: Option[String] = None)
    extends WithId[String]
    with ToCreate[RawDatabase] {
  override val id: String = this.name

  // UNGOVERNED is the default data domain, it is what is read and it can not be sent
  override def toCreate: RawDatabase =
    copy(dataDomainExternalId = dataDomainExternalId.filterNot(_ === RawDatabase.Ungoverned))
}

object RawDatabase {
  val Ungoverned = "UNGOVERNED"
}

// Moves a database to another data domain. The data domain is the only field of a database that can
// be updated.
final case class RawDatabaseUpdate(name: String, dataDomainExternalId: String)

final case class RawTable(name: String) extends WithId[String] with ToCreate[RawTable] {
  override val id: String = this.name

  override def toCreate: RawTable = this
}

final case class RawRow(
    key: String,
    columns: Map[String, Json],
    lastUpdatedTime: Option[Instant] = None
) extends ToCreate[RawRow] {
  override def toCreate: RawRow = this
}

final case class RawRowKey(key: String)

final case class RawRowFilter(
    minLastUpdatedTime: Option[Instant] = None,
    maxLastUpdatedTime: Option[Instant] = None,
    columns: Option[Seq[String]] = None
)
