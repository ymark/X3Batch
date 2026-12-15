package gr.forth.ics.isl.x3batch;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.stream.Stream;

/**
 * @author Yannis Marketakis (marketak 'at' ics 'dot' forth 'dot' gr)
 */
public class X3Batch {

    public static void main(String[] args) throws IOException {
        System.out.println("Initializing (folder structure and purge old files)");
        initFolders();
        
        System.out.println("Transforming XLSX to XML");
//        Xlsx2Xml.executePipeline(Path.of("Y:/Projects/SPARRK-UA/technical/xlsx/"), Path.of("Y:/Projects/SPARRK-UA/technical/xml/v2/"));
        Xlsx2Xml.executePipeline(Path.of(Resources.XLSX_FOLDER_NAME), Path.of(Resources.XML_FOLDER_NAME));
        
        System.out.println("XML --> RDF");
        Transformer.transformAll(Path.of(Resources.XML_FOLDER_NAME));
        
    }
    
    private static void initFolders() throws IOException{
        deleteDirectory(Path.of(Resources.XML_FOLDER_NAME));
        deleteDirectory(Path.of(Resources.RDF_FOLDER_NAME));
        new File(Resources.XML_FOLDER_NAME).mkdir();
        new File(Resources.RDF_FOLDER_NAME).mkdir();
    }
    
    public static void deleteDirectory(Path directory) throws IOException {
        if (Files.notExists(directory)) {
            return;
        }
        try (Stream<Path> paths = Files.walk(directory)) {
            for (Path path : (Iterable<Path>) paths
                    .sorted(Comparator.reverseOrder())::iterator) {
                Files.delete(path);
            }
        }
}
    
}
