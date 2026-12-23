package com.campusride.identity;

import static java.nio.file.LinkOption.NOFOLLOW_LINKS;
import static java.nio.file.StandardOpenOption.CREATE_NEW;
import static java.nio.file.StandardOpenOption.WRITE;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.AclEntry;
import java.nio.file.attribute.AclEntryPermission;
import java.nio.file.attribute.AclEntryType;
import java.nio.file.attribute.AclFileAttributeView;
import java.nio.file.attribute.FileAttribute;
import java.nio.file.attribute.PosixFileAttributes;
import java.nio.file.attribute.PosixFilePermissions;
import java.nio.file.attribute.UserPrincipal;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/** Local credentials may only be written to a verified private filesystem location. */
final class PrivateOutboxDirectory {
    private static final String DIRECTORY_MODE = "rwx------";
    private static final String MESSAGE_MODE = "rw-------";
    private final Path directory;
    private final boolean posix;
    private final UserPrincipal owner;

    PrivateOutboxDirectory(Path path) throws IOException {
        directory = path.toAbsolutePath().normalize();
        var views = directory.getFileSystem().supportedFileAttributeViews();
        posix = views.contains("posix");
        if (!posix && !views.contains("acl")) {
            throw new IOException("Outbox filesystem requires POSIX permissions or Windows ACLs");
        }
        String account = System.getProperty("user.name");
        String domain = System.getenv("USERDOMAIN");
        if (!posix && domain != null && !domain.isBlank()) {
            account = domain + "\\" + account;
        }
        owner = directory.getFileSystem().getUserPrincipalLookupService().lookupPrincipalByName(account);
        if (posix) {
            Files.createDirectories(directory, privateAttribute(DIRECTORY_MODE));
        } else {
            Path parent = directory.getParent();
            if (parent == null || !parent.toRealPath().equals(parent)) {
                throw new IOException("Outbox requires an existing parent without symbolic links or junctions");
            }
            try {
                Files.createDirectory(directory, privateAttribute(DIRECTORY_MODE));
                secureNewWindowsPath(directory);
            } catch (FileAlreadyExistsException ignored) {
                // Verify the existing directory without attempting to repair its access.
            }
        }
        verifyDirectory();
    }

    void write(String message) throws IOException {
        verifyDirectory();
        Path file = directory.resolve(UUID.randomUUID() + ".txt");
        boolean created = false;
        try (var channel = Files.newByteChannel(file, Set.of(CREATE_NEW, WRITE), privateAttribute(MESSAGE_MODE))) {
            created = true;
            if (!posix) {
                secureNewWindowsPath(file);
            }
            verifyAccess(file, MESSAGE_MODE);
            var bytes = StandardCharsets.UTF_8.encode(message);
            while (bytes.hasRemaining()) {
                channel.write(bytes);
            }
        } catch (IOException failure) {
            if (created) {
                try {
                    Files.deleteIfExists(file);
                } catch (IOException cleanupFailure) {
                    failure.addSuppressed(cleanupFailure);
                }
            }
            throw failure;
        }
    }

    private void verifyDirectory() throws IOException {
        if (!Files.isDirectory(directory, NOFOLLOW_LINKS) || !directory.toRealPath().equals(directory)) {
            throw new IOException("Outbox must be a directory without symbolic links or junctions");
        }
        verifyAccess(directory, DIRECTORY_MODE);
    }

    private void verifyAccess(Path path, String mode) throws IOException {
        if (posix) {
            var attributes = Files.readAttributes(path, PosixFileAttributes.class, NOFOLLOW_LINKS);
            if (owner.equals(attributes.owner()) && PosixFilePermissions.fromString(mode).equals(attributes.permissions())) {
                return;
            }
        } else {
            var view = Files.getFileAttributeView(path, AclFileAttributeView.class, NOFOLLOW_LINKS);
            if (owner.equals(view.getOwner()) && view.getAcl().equals(ownerOnlyAcl())) {
                return;
            }
        }
        throw new IOException("Outbox requires owner-only access. Check filesystem permissions for " + path);
    }

    private void secureNewWindowsPath(Path path) throws IOException {
        // An elevated Windows process can create objects with Administrators as the default owner.
        // Set an explicit owner only on newly created objects whose initial ACL was supplied above.
        var view = Files.getFileAttributeView(path, AclFileAttributeView.class, NOFOLLOW_LINKS);
        if (!owner.equals(view.getOwner())) {
            view.setOwner(owner);
        }
        if (!view.getAcl().equals(ownerOnlyAcl())) {
            view.setAcl(ownerOnlyAcl());
        }
    }

    private FileAttribute<?> privateAttribute(String mode) {
        if (posix) {
            return PosixFilePermissions.asFileAttribute(PosixFilePermissions.fromString(mode));
        }
        return new FileAttribute<List<AclEntry>>() {
            @Override
            public String name() {
                return "acl:acl";
            }

            @Override
            public List<AclEntry> value() {
                return ownerOnlyAcl();
            }
        };
    }

    private List<AclEntry> ownerOnlyAcl() {
        return List.of(AclEntry.newBuilder()
                .setType(AclEntryType.ALLOW)
                .setPrincipal(owner)
                .setPermissions(EnumSet.allOf(AclEntryPermission.class))
                .build());
    }
}
