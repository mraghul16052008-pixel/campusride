package com.campusride.identity;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpSession;
import static org.assertj.core.api.Assertions.assertThat;
class LocalSessionRegistryTest {
 @Test void sessionBindingExpiresAndIsInvalidatedWithoutSessionCookie() {
  var registry=new LocalSessionRegistry();var session=new MockHttpSession();session.setMaxInactiveInterval(60);UUID user=UUID.randomUUID();registry.register(user,session);
  UUID binding=registry.bindingFor(user,session);Instant before=Instant.ofEpochMilli(session.getLastAccessedTime()+59999);Instant atExpiry=Instant.ofEpochMilli(session.getLastAccessedTime()+60000);
  assertThat(binding).isNotNull();assertThat(registry.valid(user,binding,before)).isTrue();assertThat(registry.valid(user,binding,atExpiry)).isFalse();
  registry.register(user,session);assertThat(registry.valid(user,binding,Instant.now())).isFalse();UUID replacement=registry.bindingFor(user,session);session.invalidate();assertThat(registry.valid(user,replacement,Instant.now())).isFalse();
 }
}
