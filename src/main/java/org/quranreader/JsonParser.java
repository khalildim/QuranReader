package org.quranreader;

import java.io.BufferedReader;
import java.io.FileReader;
import org.json.simple.JSONObject;
import org.json.simple.parser.JSONParser;



public class JsonParser {
    public String path;

    public JsonParser(String path){
        this.path = path;
    }
    public static String getJSONFromFile(String filename) {
        String jsonText = "";
        try {
            BufferedReader bufferedReader =
                    new BufferedReader(new FileReader(filename));

            String line;
            while ((line = bufferedReader.readLine()) != null) {
                jsonText += line + "\n";
            }

            bufferedReader.close();

        } catch (Exception e) {
            e.printStackTrace();
        }

        return jsonText;
    }
    public JSONObject getData(){
        String strJson = getJSONFromFile(path);

        System.out.println(strJson);
        try {
            JSONParser parser = new JSONParser();
            JSONObject mainJson = (JSONObject) parser.parse(strJson);

            return mainJson;
        }
        catch(Exception ex) {
            ex.printStackTrace();
        }
        return null;
    }
}
