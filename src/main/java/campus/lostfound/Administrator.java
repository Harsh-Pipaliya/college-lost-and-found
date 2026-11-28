package campus.lostfound;

public final class Administrator extends User {
    Administrator(long id, String name, String email, boolean active) {
        super(id, name, email, active);
    }

    @Override public boolean isAdmin() { return true; }
}
