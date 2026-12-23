package com.campusride.identity;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.mock.env.MockEnvironment;
import java.nio.file.Files;
import java.nio.file.Path;
import static org.assertj.core.api.Assertions.*;
class LocalOutboxOriginTest {
 @Test void refusesToWriteAfterOutboxPermissionsBecomePublic(@TempDir Path parent) throws Exception {
  var directory = parent.resolve("outbox");
  var outbox = new PrivateOutboxDirectory(directory);
  if (directory.getFileSystem().supportedFileAttributeViews().contains("posix")) {
   Files.setPosixFilePermissions(directory, java.nio.file.attribute.PosixFilePermissions.fromString("rwxr-xr-x"));
  } else {
   var acl = Files.getFileAttributeView(directory, java.nio.file.attribute.AclFileAttributeView.class);
   var entries = new java.util.ArrayList<>(acl.getAcl());
   var everyone = directory.getFileSystem().getUserPrincipalLookupService().lookupPrincipalByName("Everyone");
   entries.add(java.nio.file.attribute.AclEntry.newBuilder()
       .setType(java.nio.file.attribute.AclEntryType.ALLOW)
       .setPrincipal(everyone)
       .setPermissions(java.nio.file.attribute.AclEntryPermission.LIST_DIRECTORY)
       .build());
   acl.setAcl(entries);
  }
  assertThatThrownBy(() -> outbox.write("fictional credential")).isInstanceOf(java.io.IOException.class);
  try (var files = Files.list(directory)) {
   assertThat(files).isEmpty();
  }
 }
 @Test void acceptsOnlyLoopbackHttpOriginsWithUnprivilegedPorts() {
  assertThat(LocalOutbox.validateFrontendOrigin("http://localhost:5173")).isEqualTo("http://localhost:5173");
  assertThat(LocalOutbox.validateFrontendOrigin("http://127.0.0.1:15175")).isEqualTo("http://127.0.0.1:15175");
  for(String origin:new String[]{"https://localhost:5173","http://example.com:5173","http://127.0.0.2:5173","http://localhost:80","http://localhost:5173/path","http://user@localhost:5173","http://localhost:5173?token=x","http://localhost:5173#x","http://localhost"}) assertThatThrownBy(()->LocalOutbox.validateFrontendOrigin(origin)).isInstanceOf(IllegalArgumentException.class);
 }
 @Test void deliveryUsesConfiguredAndDefaultLocalOrigins(@TempDir Path parent) throws Exception {
  var env=new MockEnvironment().withProperty("server.address","127.0.0.1");env.setActiveProfiles("local");
  Path first=parent.resolve("first");var outbox=new LocalOutbox(env,first.toString(),"jdbc:postgresql://127.0.0.1/example");outbox.deliver("activation","student@example.test","fictional-token");
  try(var files=Files.list(first)){assertThat(Files.readString(files.findFirst().orElseThrow())).contains("http://localhost:5173/activate?");}
  env.setProperty("CAMPUSRIDE_FRONTEND_ORIGIN","http://127.0.0.1:15175");Path second=parent.resolve("second");var alternate=new LocalOutbox(env,second.toString(),"jdbc:postgresql://127.0.0.1/example");alternate.deliver("reset","student@example.test","fictional-token");
  try(var files=Files.list(second)){assertThat(Files.readString(files.findFirst().orElseThrow())).contains("http://127.0.0.1:15175/reset-password?");}
  env.setProperty("CAMPUSRIDE_FRONTEND_ORIGIN","http://example.com:5173");assertThatThrownBy(()->new LocalOutbox(env,parent.resolve("rejected").toString(),"jdbc:postgresql://127.0.0.1/example")).isInstanceOf(IllegalArgumentException.class);assertThat(Files.exists(parent.resolve("rejected"))).isFalse();
 }
}
