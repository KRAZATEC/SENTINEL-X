package com.sentinelx.auth;

import jakarta.persistence.*;
import java.util.UUID;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

@Entity
@Table(name="users")
class User {
  @Id UUID id;
  @Column(length=254) String email;
  @Column(name="password_hash",columnDefinition="text") String password;
  protected User(){}
  User(String email,String hash){this.id=UUID.randomUUID();this.email=email;this.password=hash;}
}

interface Users extends JpaRepository<User,UUID> {
  Optional<User> findByEmail(String email);
}
