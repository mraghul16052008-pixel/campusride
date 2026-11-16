package com.campusride.trips;

import java.time.*;
import tools.jackson.databind.JsonNode;

/** Compare explicit database-resolved instants without normalizing gaps or overlaps. */
final class TripTimezoneAgreement {
 private TripTimezoneAgreement() {}
 static void verify(JsonNode occurrence){
  try{
   var material=occurrence.get("material");var day=LocalDate.parse(material.get("serviceDate").asText());
   var rules=ZoneId.of(material.get("timezone").asText()).getRules();
   for(var stop:material.get("stops")){
    var time=stop.get("time");var instant=stop.get("instant");
    if(time.isNull()){if(!instant.isNull())throw new IllegalArgumentException();continue;}
    var local=day.atTime(LocalTime.parse(time.asText()));var offsets=rules.getValidOffsets(local);
    if(offsets.size()!=1||!local.toInstant(offsets.getFirst()).equals(Instant.parse(instant.asText())))throw new IllegalArgumentException();
   }
  }catch(RuntimeException e){throw new TripOperationService.Problem(409,"TIMEZONE_RULES_MISMATCH");}
 }
}
