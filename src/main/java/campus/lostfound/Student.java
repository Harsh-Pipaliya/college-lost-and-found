package campus.lostfound;

public final class Student extends User {
    Student(long id, String name, String email, boolean active) {
        super(id, name, email, active);
    }

    @Override public boolean isAdmin() { return false; }
}
