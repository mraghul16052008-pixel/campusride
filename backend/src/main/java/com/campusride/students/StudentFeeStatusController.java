package com.campusride.students;
import com.campusride.identity.PrincipalState;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;
@RestController
@RequestMapping("/api/v1/students/me/fee-status")
public class StudentFeeStatusController {
 private final JdbcTemplate jdbc;
 public StudentFeeStatusController(JdbcTemplate jdbc) {this.jdbc=jdbc;}
 public record Item(String periodLabel,String status,String currency,String feeAmount,String paidAmount,String outstandingAmount,String outstandingSource,LocalDate paymentDate,String receiptReference) {}
 public record Response(String status,List<Item> records) {}
 @GetMapping public ResponseEntity<Response> status(Authentication auth) {
  UUID user=((PrincipalState)auth.getPrincipal()).userId();
  var student=jdbc.query("SELECT s.id,s.college_id FROM student_profiles s JOIN users u ON u.id=s.user_id AND u.college_id=s.college_id JOIN colleges c ON c.id=s.college_id JOIN user_roles r ON r.college_id=u.college_id AND r.user_id=u.id AND r.role_code='STUDENT' WHERE u.id=? AND u.status='ACTIVE' AND s.eligibility='APPROVED' AND c.status='ACTIVE'",(rs,n)->new UUID[]{rs.getObject(1,UUID.class),rs.getObject(2,UUID.class)},user).stream().findFirst().orElseThrow(()->new ResponseStatusException(HttpStatus.FORBIDDEN));
  var rows=jdbc.query("SELECT DISTINCT ON (period_key) period_label,status,currency,fee_amount,paid_amount,outstanding_amount,payment_date,receipt_reference,period_key,recorded_at FROM student_fee_status_records WHERE college_id=? AND student_profile_id=? ORDER BY period_key,version DESC",(rs,n)->{
   BigDecimal fee=rs.getBigDecimal("fee_amount"),paid=rs.getBigDecimal("paid_amount"),outstanding=rs.getBigDecimal("outstanding_amount");String source=outstanding!=null?"COLLEGE_RECORDED":null;
   if(outstanding==null&&fee!=null&&paid!=null){outstanding=fee.subtract(paid);source="CALCULATED";}
   return new Item(rs.getString("period_label"),rs.getString("status"),rs.getString("currency"),string(fee),string(paid),string(outstanding),source,rs.getDate("payment_date")==null?null:rs.getDate("payment_date").toLocalDate(),rs.getString("receipt_reference"));
  },student[1],student[0]);
  return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(new Response(rows.isEmpty()?"NOT_AVAILABLE":null,rows));
 }
 private static String string(BigDecimal value) {return value==null?null:value.toPlainString();}
}
