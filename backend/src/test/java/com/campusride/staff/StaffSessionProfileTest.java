package com.campusride.staff;

import com.campusride.identity.LocalSessionRegistry;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.web.server.ResponseStatusException;
import static org.assertj.core.api.Assertions.*;

class StaffSessionProfileTest {
 private final LocalSessionRegistry registry=new LocalSessionRegistry();
 private final StaffIdentityStore.Account account=new StaffIdentityStore.Account(UUID.randomUUID(),UUID.randomUUID(),"Fictional college","fictional@example.test","Fictional staff","not-a-credential",0);
 @Test void bindingIsStableOpaqueAndDifferentForEveryNewSession(){
  var one=new MockHttpSession();registry.register(account.id(),one);
  var profile=StaffAuthController.profile(account,one,registry);
  assertThat(profile).containsOnlyKeys("name","collegeName","role","sessionBinding");
  assertThat(profile).isEqualTo(StaffAuthController.profile(account,one,registry));
  UUID binding=UUID.fromString((String)profile.get("sessionBinding"));assertThat(binding.version()).isEqualTo(4);
  assertThat(binding.toString()).isNotEqualTo(one.getId()).isNotEqualTo(account.id().toString());
  var two=new MockHttpSession();registry.register(account.id(),two);
  assertThat(StaffAuthController.profile(account,two,registry).get("sessionBinding")).isNotEqualTo(binding.toString());
 }
 @Test void missingForeignOrInvalidatedSessionCannotProduceProfile(){
  var session=new MockHttpSession();registry.register(UUID.randomUUID(),session);
  assertThatThrownBy(()->StaffAuthController.profile(account,null,registry)).isInstanceOf(ResponseStatusException.class);
  assertThatThrownBy(()->StaffAuthController.profile(account,session,registry)).isInstanceOf(ResponseStatusException.class);
  registry.register(account.id(),session);session.invalidate();
  assertThatThrownBy(()->StaffAuthController.profile(account,session,registry)).isInstanceOf(ResponseStatusException.class);
 }
}
