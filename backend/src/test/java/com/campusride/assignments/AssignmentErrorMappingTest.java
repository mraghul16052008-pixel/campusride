package com.campusride.assignments;
import java.sql.SQLException;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataAccessResourceFailureException;
import static org.assertj.core.api.Assertions.assertThat;
class AssignmentErrorMappingTest {
 @Test void concurrencyFailuresAreRetryableAndDoNotExposeSql(){
  var controller=new AssignmentManagementController(null);
  for(String state:new String[]{"40P01","40001"}){
   var response=controller.database(new DataAccessResourceFailureException("private",new SQLException("private database detail",state)));
   assertThat(response.getStatusCode().value()).isEqualTo(409);
   assertThat(response.getBody().toString()).contains("RETRYABLE_CONFLICT").doesNotContain("private");
  }
 }
}
