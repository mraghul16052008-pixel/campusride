package com.campusride.identity;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.Arrays;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

@Component
@Profile("local")
public class LocalOutbox {
    private final Path directory;
    private final String frontendOrigin;
    public LocalOutbox(Environment environment, @Value("${CAMPUSRIDE_OUTBOX_DIR}") String outbox, @Value("${spring.datasource.url}") String databaseUrl) throws IOException {
        if (environment.getActiveProfiles().length != 1 || !Arrays.asList(environment.getActiveProfiles()).contains("local")) throw new IllegalStateException("Local outbox requires the local profile alone");
        String address = environment.getProperty("server.address", "");
        if (!address.equals("127.0.0.1") && !address.equals("::1")) throw new IllegalStateException("Local mode requires a loopback server address");
        String host;
        try { host = java.net.URI.create(databaseUrl.substring("jdbc:".length())).getHost(); }
        catch (RuntimeException e) { throw new IllegalStateException("Invalid local PostgreSQL URL", e); }
        if (!"127.0.0.1".equals(host) && !"localhost".equalsIgnoreCase(host) && !"::1".equals(host)) throw new IllegalStateException("Local mode requires a loopback PostgreSQL server");
        frontendOrigin = validateFrontendOrigin(environment.getProperty("CAMPUSRIDE_FRONTEND_ORIGIN", "http://localhost:5173"));
        directory = Path.of(outbox).toAbsolutePath().normalize();
        Files.createDirectories(directory, PosixFilePermissions.asFileAttribute(PosixFilePermissions.fromString("rwx------")));
        if (Files.isSymbolicLink(directory) || !Files.isDirectory(directory, LinkOption.NOFOLLOW_LINKS)) throw new IllegalStateException("Invalid outbox directory");
        var attrs = Files.readAttributes(directory, java.nio.file.attribute.PosixFileAttributes.class, LinkOption.NOFOLLOW_LINKS);
        if (!attrs.owner().getName().equals(System.getProperty("user.name")) || !attrs.permissions().equals(PosixFilePermissions.fromString("rwx------"))) throw new IllegalStateException("Outbox directory must be owned by the current user and mode 0700");
    }
    public void deliver(String kind, String email, String token) throws IOException {
        String path = switch (kind) { case "activation" -> "/activate"; case "reset" -> "/reset-password"; case "staff-activation" -> "/staff/activate"; case "staff-reset" -> "/staff/reset-password"; default -> throw new IllegalArgumentException("Unknown delivery type"); };
        String message = "Local demonstration delivery\nTo: " + email + "\n" + frontendOrigin + path + "?token=" + token + "\n";
        var file = directory.resolve(UUID.randomUUID() + ".txt");
        try (var channel = Files.newByteChannel(file, java.util.Set.of(StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE), PosixFilePermissions.asFileAttribute(PosixFilePermissions.fromString("rw-------")))) {
            channel.write(StandardCharsets.UTF_8.encode(message));
        }
    }
    public static String validateFrontendOrigin(String value) {
        try {
            var uri=java.net.URI.create(value); String host=uri.getHost(); int port=uri.getPort();
            if (!"http".equals(uri.getScheme()) || host==null || !(host.equalsIgnoreCase("localhost") || host.equals("127.0.0.1") || host.equals("[::1]") || host.equals("::1")) || port<1024 || port>65535 || uri.getRawUserInfo()!=null || uri.getRawQuery()!=null || uri.getRawFragment()!=null || (uri.getRawPath()!=null && !uri.getRawPath().isEmpty())) throw new IllegalArgumentException();
            return uri.toASCIIString();
        } catch (RuntimeException e) { throw new IllegalArgumentException("Frontend origin must be a loopback HTTP origin with an unprivileged port"); }
    }
}
