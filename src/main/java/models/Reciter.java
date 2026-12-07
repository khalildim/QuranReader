package models;

public class Reciter {
    private final String id;
    private final String name;
    private final String basePath;
    private final String filePattern;

    public Reciter(String id, String name, String basePath, String filePattern){
        this.id = id;
        this.name = name;
        this.basePath = basePath;
        this.filePattern = filePattern;
    }
    public String getId() { return id; }
    public String getName() { return name; }
    public String getPath() { return basePath; }
    public String getPattern(){return filePattern;}

    @Override
    public String toString() {
        return name;  // only show name in ListView
    }
}
