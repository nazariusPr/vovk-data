package org.nazarius.VovkDataCore.fixtures;

import org.nazarius.VovkDataCore.annotations.Column;
import org.nazarius.VovkDataCore.annotations.Entity;
import org.nazarius.VovkDataCore.annotations.PrimaryKey;
import org.nazarius.VovkDataCore.annotations.Validate;

@Entity(name = "test_users")
public class TestUser {

    @PrimaryKey
    private Long id;

    @Column(name = "user_name")
    @Validate(notNull = true, minLength = 2, maxLength = 50)
    private String name;

    @Validate(email = true)
    private String email;

    @Validate(positive = true)
    private Integer age;

    public TestUser() {}

    public TestUser(Long id, String name, String email, Integer age) {
        this.id = id;
        this.name = name;
        this.email = email;
        this.age = age;
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getEmail() {
        return email;
    }

    public void setEmail(String email) {
        this.email = email;
    }

    public Integer getAge() {
        return age;
    }

    public void setAge(Integer age) {
        this.age = age;
    }
}
