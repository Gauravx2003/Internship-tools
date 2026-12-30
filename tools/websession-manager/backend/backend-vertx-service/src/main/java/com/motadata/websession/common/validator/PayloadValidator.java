package com.motadata.websession.common.validator;

import com.motadata.websession.common.error.ApiException;
import com.motadata.websession.common.error.ErrorCodes;
import com.motadata.websession.common.util.JsonUtil;
import io.vertx.core.Future;
import io.vertx.core.json.JsonObject;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.function.Predicate;

public class PayloadValidator
{

  private record Rule(Predicate<JsonObject> isInvalid, String message)
  {

  }

  private final JsonObject payload;

  private final List<Rule> rules = new ArrayList<>();

  private PayloadValidator(JsonObject payload)
  {

    this.payload = payload;
  }

  public static PayloadValidator of(JsonObject payload)
  {

    return new PayloadValidator(payload);
  }

  public PayloadValidator requireNonEmpty(String field, String message)
  {

    rules.add(new Rule(json -> json.getString(field).isBlank(), message));

    return this;
  }

  public PayloadValidator nonEmptyIfPresent(String field, String message)
  {

    rules.add(new Rule(json -> json.containsKey(field) && json.getString(field).isBlank(), message));

    return this;
  }

  public PayloadValidator requireMinLength(String field, int minLength, String message)
  {

    rules.add(new Rule(json ->
    {
      String value = json.getString(field);

      return value.length() < minLength;
    }, message));

    return this;
  }

  public PayloadValidator requireMaxLength(String field, int maxLength, String message)
  {

    rules.add(new Rule(json ->
    {
      String value = json.getString(field);

      return value.length() > maxLength;
    }, message));

    return this;
  }

  public PayloadValidator validPortIfPresent(String field, String message)
  {

    rules.add(new Rule(json ->
    {
      Integer port = json.getInteger(field);

      if (port == null)
      {
        return false;
      }

      return port < 1 || port > 65535;
    }, message));

    return this;
  }

  public PayloadValidator validIdIfPresent(String field, String message)
  {

    rules.add(new Rule(json ->
    {

      Long value = json.getLong(field);
      
      return value != null && value <= 0;

    }, message));

    return this;
  }

  public PayloadValidator oneOfIfPresent(String field, Set<String> allowedValues, String message)
  {

    rules.add(new Rule(json ->
    {
      String value = json.getString(field);

      return value != null && !allowedValues.contains(value);
    }, message));

    return this;
  }

  public Future<Void> validate()
  {

    if (payload == null)
    {
      return Future.failedFuture(invalid("Request body must be a JSON object"));
    }

    for (Rule rule : rules)
    {
      if (rule.isInvalid().test(payload))
      {
        return Future.failedFuture(invalid(rule.message()));
      }
    }

    return Future.succeededFuture();
  }

  private static ApiException invalid(String message)
  {

    return new ApiException(400, ErrorCodes.INVALID_REQUEST, message);
  }
}
