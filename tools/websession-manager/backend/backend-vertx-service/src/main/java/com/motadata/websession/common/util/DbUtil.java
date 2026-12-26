package com.motadata.websession.common.util;

import io.vertx.core.json.JsonArray;
import io.vertx.core.json.JsonObject;
import io.vertx.sqlclient.Row;
import io.vertx.sqlclient.RowSet;

import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.function.Function;

public final class DbUtil
{

  private DbUtil()
  {

  }

  public static String timestamp(Row row, String column)
  {

    OffsetDateTime value = row.getOffsetDateTime(column);

    System.out.println("values is: " + value);
    System.out.println("OffsetDateTime is: " + value.getOffset());
    System.out.println("Instant is: " + value.toInstant());

    return value == null ? null : value.toInstant().toString();
  }

  public static Optional<JsonObject> first(RowSet<Row> rows, Function<Row, JsonObject> mapper)
  {

    for (Row row : rows)
    {
      return Optional.of(mapper.apply(row));
    }

    return Optional.empty();
  }

  public static JsonArray all(RowSet<Row> rows, Function<Row, JsonObject> mapper)
  {

    JsonArray result = new JsonArray();

    for (Row row : rows)
    {
      result.add(mapper.apply(row));
    }

    return result;
  }
}
