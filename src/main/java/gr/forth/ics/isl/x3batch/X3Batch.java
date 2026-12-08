package gr.forth.ics.isl.x3batch;

import java.nio.file.Path;

/**
 * @author Yannis Marketakis (marketak 'at' ics 'dot' forth 'dot' gr)
 */
public class X3Batch {

    public static void main(String[] args) {
        System.out.println("xlsx -- > XML ");
        Xlsx2Xml.executePipeline(Path.of("Y:/Projects/SPARRK-UA/technical/xlsx/"), Path.of("Y:/Projects/SPARRK-UA/technical/xml/v2/"));
        
        System.out.println("XML --> RDF");
        
    }
}
