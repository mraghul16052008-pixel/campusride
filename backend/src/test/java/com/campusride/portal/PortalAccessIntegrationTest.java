package com.campusride.portal;

import java.net.CookieManager;
import java.net.CookiePolicy;
import java.net.URI;
import java.net.http.*;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.Map;
import java.util.UUID;
import com.campusride.testing.PostgresTestSupport;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import tools.jackson.databind.json.JsonMapper;
import static org.assertj.core.api.Assertions.*;

@Import(PostgresTestSupport.class)
@SpringBootTest(webEnvironment=SpringBootTest.WebEnvironment.RANDOM_PORT)
class PortalAccessIntegrationTest {
    @LocalServerPort int port;
    @Autowired @Qualifier("fixtureJdbc") JdbcTemplate jdbc;
    final JsonMapper json = JsonMapper.builder().build();

    HttpResponse<String> req(HttpClient client, String verb, String path, Map<String,String> data, boolean csrf) throws Exception {
        var request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + path));
        if (csrf) {
            var csr = req(client,"GET","/api/v1/auth/csrf",null,false);
            assertThat(csr.statusCode()).isEqualTo(200);
            var value = json.readTree(csr.body());
            request.header(value.get("headerName").asText(),value.get("token").asText());
        }
        if (data != null) request.header("Content-Type","application/json");
        return client.send(request.method(verb,data == null ? HttpRequest.BodyPublishers.noBody() : HttpRequest.BodyPublishers.ofString(json.writeValueAsString(data))).build(),HttpResponse.BodyHandlers.ofString());
    }

    @Test void parentAndDriverCanRedeemOnlyTheirOwnInvitesAndNeverGetStudentOrAdminAccess() throws Exception {
        var college = UUID.randomUUID();
        jdbc.update("INSERT INTO colleges(id,code,name,status) VALUES (?,?,?,'ACTIVE')",
            college,"FICTIONAL-"+college,"Fictional access college");
        var base = "/api/v1/portal/auth/";
        for (String role : new String[]{"parent","driver"}) {
            var client = HttpClient.newBuilder().cookieHandler(new CookieManager(null,CookiePolicy.ACCEPT_ALL)).build();
            var id = UUID.randomUUID();
            var email = id + "@example.test";
            var bytes = new byte[32]; new SecureRandom().nextBytes(bytes);
            var code = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
            jdbc.update("""
                INSERT INTO portal_accounts(id,college_id,account_role,email,display_name,invite_hash,invite_expires_at)
                VALUES (?,?,?,?,?,?,now()+interval '30 minutes')
                """, id,college,role.toUpperCase(java.util.Locale.ROOT),email,"Fictional role",PortalIdentity.inviteHash(code));
            var password = "fictional " + UUID.randomUUID();
            var invite = Map.of("token",code,"password",password);
            var login = Map.of("email",email,"password",password);
            assertThat(req(client,"POST",base+role+"/login",login,true).statusCode()).isEqualTo(401);
            assertThat(req(client,"POST",base+role+"/activate",invite,false).statusCode()).isEqualTo(403);
            assertThat(req(client,"POST",base+(role.equals("parent")?"driver":"parent")+"/activate",invite,true).statusCode()).isEqualTo(400);
            assertThat(req(client,"POST",base+role+"/activate",invite,true).statusCode()).isEqualTo(200);
            assertThat(req(client,"POST",base+role+"/activate",invite,true).statusCode()).isEqualTo(400);
            assertThat(req(client,"POST",base+role+"/login",login,true).statusCode()).isEqualTo(200);
            var session = req(client,"GET","/api/v1/auth/session",null,false);
            assertThat(session.statusCode()).isEqualTo(200);
            assertThat(json.readTree(session.body()).get("role").asText()).isEqualTo(role.toUpperCase(java.util.Locale.ROOT));
            assertThat(session.body()).doesNotContain(email,"studentNumber","sessionBinding");
            assertThat(req(client,"GET","/api/v1/students/me",null,false).statusCode()).isEqualTo(403);
            assertThat(req(client,"GET","/api/v1/staff/me",null,false).statusCode()).isEqualTo(403);
            jdbc.update("UPDATE portal_accounts SET status='DISABLED' WHERE id=?",id);
            jdbc.update("UPDATE portal_accounts SET status='ACTIVE' WHERE id=?",id);
            assertThat(req(client,"GET","/api/v1/auth/session",null,false).statusCode()).isEqualTo(401);
        }
    }
}
