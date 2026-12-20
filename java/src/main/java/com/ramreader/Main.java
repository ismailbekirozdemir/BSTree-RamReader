package com.ramreader;

public class Main {
    public static void main(String[] args) {
        try (TreeEngine engine = new TreeEngine()){
            engine.start("D:\\BSTree-RamReader\\writer.exe", 
                    "D:\\BSTree-RamReader\\reader.exe");

            System.out.println(engine.getWriterPid() + "||" + engine.getRootPtrHex());
            if(engine.readTree() == null){
                System.out.println("Agac bos");
            }
            engine.add(10);
            engine.add(5);
            engine.add(20);
            engine.add(30);
            engine.add(50);

            engine.delete(50);
            System.out.println(engine.readTree());
            
        } catch (Exception e) {
            e.printStackTrace();
        }
    }
}
