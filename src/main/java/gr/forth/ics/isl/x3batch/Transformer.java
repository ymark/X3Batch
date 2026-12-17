package gr.forth.ics.isl.x3batch;

import gr.forth.Labels;
import gr.forth.ics.isl.x3ml.X3MLEngine;
import static gr.forth.ics.isl.x3ml.X3MLEngine.exception;
import gr.forth.ics.isl.x3ml.X3MLEngineFactory;
import gr.forth.Utils;
import gr.forth.ics.isl.x3ml.X3MLGeneratorPolicy;
import gr.forth.ics.isl.x3ml.engine.Generator;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.InputStream;
import java.io.PrintStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.stream.Stream;
import javax.xml.parsers.DocumentBuilderFactory;
import org.w3c.dom.Element;


/**
 * @author Yannis Marketakis (marketak 'at' ics 'dot' forth 'dot' gr)
 */
public class Transformer {
    
    public static void transformAll(Path xmlFolder) throws FileNotFoundException, IOException{
        Collection<InputStream> inputStreams=new ArrayList<>();
        try (Stream<Path> paths = Files.list(xmlFolder)) {
            for (Path path : paths.filter(Files::isRegularFile).toList()) {
                inputStreams.add(Files.newInputStream(path));
            }
        }
//        
//        for(File xmlFile : xmlFolder.toFile().listFiles()){
            transformResource(inputStreams, new File(Resources.X3ML_MAPPINGS_FILENAME), new File(Resources.GENERATOR_POLICY_FILENAME), new File(Resources.RDF_OUTPUT_FILENAME));
//        }
    }
    
    private static void transformResource(Collection<InputStream> inputs, File mappingsFile, File generatorPolicyFile, File outputFile) throws FileNotFoundException{
//        System.out.println("Transforming file: "+input.getAbsolutePath()+"\t to file: "+outputFile.getAbsolutePath());
        X3MLEngine engine=X3MLEngine.load(new FileInputStream(mappingsFile));
        Generator policy=X3MLGeneratorPolicy.load(new FileInputStream(generatorPolicyFile),X3MLGeneratorPolicy.createUUIDSource(0));
        X3MLEngine.Output output = engine.execute(Utils.parseMultipleXMLFiles(inputs), policy);
        output.write(new PrintStream(outputFile), Labels.OUTPUT_MIME_TYPE_RDF_XML);

    }
    
    private static Element document(String path) {
        try {
            return documentBuilderFactory().newDocumentBuilder().parse(new File(path)).getDocumentElement();
        }
        catch (Exception e) {
            throw exception("Unable to parse " + path+"\n"+e.toString());
        }
    }
    
    private static DocumentBuilderFactory documentBuilderFactory() {
        DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
        factory.setNamespaceAware(true);
        return factory;
    }
    
    private static String getRdfFilePath(File xmlFile){
        return xmlFile.getName().replace(".xml", ".rdf");
    }
}
