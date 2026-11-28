package campus.lostfound;

/** An account snapshot. The service checks its current permissions for each operation. */
public abstract sealed class User permits Student, Administrator {
    private final long id;
    private final String name;
    private final String email;
    private final boolean active;

    User(long id, String name, String email, boolean active) {
        this.id = id;
        this.name = name;
        this.email = email;
        this.active = active;
    }

    public long id() { return id; }
    public String name() { return name; }
    public String email() { return email; }
    public boolean active() { return active; }
    public abstract boolean isAdmin();
}
