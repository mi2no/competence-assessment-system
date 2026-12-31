package org.wildfly.examples.course;

import jakarta.persistence.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import org.wildfly.examples.user.User;

import java.io.Serializable;

@Entity
@Table(name = "course_member")
@IdClass(CourseMember.Key.class)
public class CourseMember {
    public record Key(long course, long user) implements Serializable {}

    public enum Role {
        STUDENT, TEACHER
    }

    /** Role in the course, e.g. STUDENT or TEACHER. */
    @JdbcTypeCode(SqlTypes.ENUM)
    @Enumerated(EnumType.ORDINAL)
    @Column(nullable = false)
    private Role role;

    @Id
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "course_id")
    private Course course;

    @Id
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id")
    private User user;

    public CourseMember() {
    }

    public Role getRole() {
        return role;
    }

    public Course getCourse() {
        return course;
    }

    public User getUser() {
        return user;
    }

    public void setRole(Role role) {
        this.role = role;
    }

    public void setCourse(Course course) {
        this.course = course;
    }

    public void setUser(User user) {
        this.user = user;
    }
}
