# TODO

## Course membership from the user's source

The university decides who belongs to a course and who teaches it, so the source
(e.g. USOS) is the source of truth, not this system. A course belongs to exactly one
source; only users from that source can be its members.

Keep `course_member` locally anyway, as a **replica** filled only by synchronization
(the application only reads it):

- JPQL authorization checks (`canAccess`, task lists, teacher views, profile) need joins
  and `EXISTS` on local tables; a remote API cannot be joined.
- The system keeps working when the source is down or rate-limited.
- History: artifacts and analyses stay after a student leaves a course. Consider marking
  memberships inactive instead of deleting them.

Plan:

1. `course(id, source_type_id, source_course_id, ..., UNIQUE(source_type_id, source_course_id))`
   (already has `source_type_id` and `source_id`).
2. `CourseDirectory` interface per source, next to `UserDirectory`:
   ```java
   public interface CourseDirectory {
       String sourceId();
       List<SourceMembership> membershipsOf(User user);
   }
   public record SourceMembership(String sourceCourseId, String courseName, CourseMember.Role role) {}
   ```
3. Sync on login (in `AuthEndpoint.login`): create missing courses by `source_course_id`,
   reconcile the user's rows in `course_member`.
4. INTERNAL implementation: a table such as `internal_course_member`, filled by hand in SQL.
5. Course name (and other descriptive data) from the source, like `UserInfo` for users.

To check / describe in the thesis:

- USOS API: `groups/participant` and `groups/lecturer` need the logged-in user's token;
  full participant lists may need extra permissions. Verify in the university's API docs.
- Limitation: a teacher sees a new student only after that student logs in, unless the
  source lets the teacher's token list group participants.

## Other

- Radar chart on the profile: approve the list of ESCO axes, then add a `competence_axis`
  mapping table and an endpoint (the chart currently shows sample data).
- `CourseRepository.getCourse`: `JOIN FETCH c.assessmentCriteria` is an inner join, so a
  course without criteria is returned as not found. Use `LEFT JOIN FETCH`.
- `course_member.role` is `int(10)` in `db.sql`; the entity uses an enum. Make the column
  `ENUM('STUDENT','TEACHER')` and map it with `EnumType.STRING`.
- Move lookups that live in endpoints (`getSingleResultOrNull`, `em.find`) to repositories
  and return `Optional` there.
