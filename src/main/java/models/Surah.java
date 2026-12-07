package models;

public class Surah {
    private final int number;
    private final String name;
    private final String name_ar;

    public Surah(int number, String name, String name_ar){
        this.number = number;
        this.name = name;
        this.name_ar = name_ar;
    }

    public int getNumber(){return number;}
    public String getName(){return number + " - " + name + " (" + name_ar + ")";}
    public String getArName(){return name_ar;}
    @Override
    public String toString(){
        return number + " - " + name + " (" + name_ar + ")";
    }

}
