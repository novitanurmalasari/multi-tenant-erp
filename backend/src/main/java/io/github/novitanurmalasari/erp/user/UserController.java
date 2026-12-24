package io.github.novitanurmalasari.erp.user;

import java.net.URI;
import java.util.List;
import java.util.UUID;

import io.github.novitanurmalasari.erp.user.UserDtos.InviteUserRequest;
import io.github.novitanurmalasari.erp.user.UserDtos.UpdateUserRequest;
import io.github.novitanurmalasari.erp.user.UserDtos.UserResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Company admins only (see SecurityConfig). */
@RestController
@RequestMapping("/api/users")
@Tag(name = "Company users")
class UserController {

    private final UserService users;

    UserController(UserService users) {
        this.users = users;
    }

    @GetMapping
    @Operation(summary = "Users of the signed-in admin's company")
    List<UserResponse> list() {
        return users.list();
    }

    @PostMapping
    @Operation(summary = "Add a user and e-mail them an invitation link to choose their password")
    ResponseEntity<UserResponse> invite(@Valid @RequestBody InviteUserRequest request) {
        UserResponse created = users.invite(request);
        return ResponseEntity.created(URI.create("/api/users/" + created.id())).body(created);
    }

    @PatchMapping("/{id}")
    @Operation(summary = "Change a colleague's role or (de)activate them; ends their sessions")
    UserResponse update(@PathVariable UUID id, @RequestBody UpdateUserRequest request) {
        return users.update(id, request);
    }

    @PostMapping("/{id}/invitation")
    @Operation(summary = "Send the invitation again with a new link (the old one stops working)")
    UserResponse resendInvitation(@PathVariable UUID id) {
        return users.resendInvitation(id);
    }

    @PostMapping("/{id}/password-reset")
    @Operation(summary = "E-mail a colleague a link to choose a new password")
    UserResponse sendPasswordReset(@PathVariable UUID id) {
        return users.sendPasswordReset(id);
    }
}
