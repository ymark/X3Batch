package gr.forth.ics.isl.x3batch;

import java.io.IOException;
import java.io.BufferedOutputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Stream;
import javax.xml.stream.XMLOutputFactory;
import javax.xml.stream.XMLStreamWriter;
import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.openxml4j.opc.OPCPackage;
import org.apache.poi.openxml4j.opc.PackageAccess;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;

/**
 * @author Yannis Marketakis (marketak 'at' ics 'dot' forth 'dot' gr)
 */
public class X3Batch {
    
    private static void executePipeline(Path xlsxFolder, Path outputFolder) {
        try {
            Files.createDirectories(outputFolder);
            try (Stream<Path> files = Files.list(xlsxFolder)) {
                files.filter(Files::isRegularFile)
                     .filter(file -> file.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".xlsx"))
                     .filter(file -> !file.getFileName().toString().startsWith("~$"))
                     .sorted()
                     .forEach(file -> {
                         System.out.println("Processing: " + file.getFileName());
                         xlsx2xml(file, outputFolder);
                     });
            }
        } catch (IOException e) {
            throw new RuntimeException("Error executing pipeline", e);
        }
    }
    
    private static void xlsx2xml(Path xlsxFile, Path outputFolder) {

        // Sheet names and corresponding XML record element names
        Map<String, String> sheets = new LinkedHashMap<>();

        sheets.put("Artworks", "Artwork");
        sheets.put("Movements", "Movement");
        sheets.put("Acquisitions", "Acquisition");
        sheets.put("Dimension", "Dimension");
        sheets.put("Valuation", "Valuation");

        String filename = xlsxFile.getFileName().toString();
        String baseFilename = filename.substring(0, filename.length() - 5);

        long workbookStart = System.nanoTime();
        System.out.println("Loading workbook: " + filename);

        try (OPCPackage pkg = OPCPackage.open(xlsxFile.toFile(), PackageAccess.READ);
             Workbook workbook = new XSSFWorkbook(pkg)) {

            System.out.printf("Workbook loaded in %.3f seconds%n",
                    elapsedSeconds(workbookStart));

            DataFormatter formatter = new DataFormatter();
            // Use saved formula results rather than recalculating the workbook.
            // Requires Apache POI 5.2.0 or later.
            formatter.setUseCachedValuesForFormulaCells(true);
            XMLOutputFactory xmlFactory = XMLOutputFactory.newInstance();
            Files.createDirectories(outputFolder);

            for (Map.Entry<String, String> entry : sheets.entrySet()) {
                String sheetName = entry.getKey();
                String elementName = entry.getValue();
                Sheet sheet = workbook.getSheet(sheetName);
                if (sheet == null) {
                    System.err.println("Sheet not found: " + sheetName
                            + " in " + filename);
                    continue;
                }

                // Retrieve the first row containing the headers
                Row headerRow = sheet.getRow(0);
                if (headerRow == null || headerRow.getLastCellNum() <= 0) {
                    System.err.println("Missing headers in sheet: " + sheetName);
                    continue;
                }

                long sheetStart = System.nanoTime();
                int numberOfColumns = headerRow.getLastCellNum();
                int originalColumns = numberOfColumns;

                // Ignore trailing columns without a meaningful header.
                while (numberOfColumns > 0 &&
                        formatter.formatCellValue(headerRow.getCell(numberOfColumns - 1))
                                .trim().isEmpty()) {
                    numberOfColumns--;
                }

                System.out.printf(
                        "Sheet: %s | last row index: %d | physical rows: %d | columns: %d (original: %d)%n",
                        sheetName, sheet.getLastRowNum(),
                        sheet.getPhysicalNumberOfRows(), numberOfColumns, originalColumns);

                if (numberOfColumns == 0) {
                    System.err.println("No non-empty headers in sheet: " + sheetName);
                    continue;
                }

                int scannedRows = 0;
                int exportedRows = 0;
                List<String> headers = new ArrayList<>();

                // Extract and normalize column headers
                for (int i = 0; i < numberOfColumns; i++) {
                    String header = formatter.formatCellValue(
                            headerRow.getCell(i));
                    headers.add(normalizeXmlElementName(header, i));
                }

                // Construct the output filename
                Path xmlFile = outputFolder.resolve(
                        baseFilename + "-" + sheetName + ".xml");

                try (OutputStream output = new BufferedOutputStream(
                        Files.newOutputStream(xmlFile), 65536)) {
                    XMLStreamWriter writer = xmlFactory.createXMLStreamWriter(output, StandardCharsets.UTF_8.name());
                    try {
                        writer.writeStartDocument("UTF-8", "1.0");
                        writer.writeCharacters("\n");
                        // Root element
                        writer.writeStartElement("root");
                        // Iterate over all rows, excluding the header row
                        for (Row row : sheet) {
                            if (row.getRowNum() == 0) {
                                continue;
                            }

                            scannedRows++;
                            if (scannedRows % 1000 == 0) {
                                System.out.printf(
                                        "%s: scanned %d rows, exported %d in %.3f seconds%n",
                                        sheetName, scannedRows, exportedRows,
                                        elapsedSeconds(sheetStart));
                            }

                            List<String> values = new ArrayList<>(numberOfColumns);
                            boolean emptyRow = true;
                            // Retrieve all cell values
                            for (int j = 0; j < numberOfColumns; j++) {
                                String value = formatter.formatCellValue(row.getCell(j));
                                values.add(value);
                                if (!value.trim().isEmpty()) {
                                    emptyRow = false;
                                }
                            }
                            // Skip completely empty rows
                            if (emptyRow) {
                                continue;
                            }

                            exportedRows++;

                            // Start the record element
                            writer.writeCharacters("\n    ");
                            writer.writeStartElement(elementName);

                            // Generate an XML element for each column
                            for (int j = 0; j < numberOfColumns; j++) {
                                writer.writeCharacters("\n        ");
                                writer.writeStartElement(headers.get(j));
                                writer.writeCharacters(values.get(j));
                                writer.writeEndElement();
                            }

                            // Close the record element
                            writer.writeCharacters("\n    ");
                            writer.writeEndElement();
                        }

                        // Close the root element
                        writer.writeCharacters("\n");
                        writer.writeEndElement();
                        writer.writeEndDocument();
                        writer.flush();
                    } finally {
                        writer.close();
                    }
                }

                System.out.printf(
                        "Generated: %s | scanned: %d | exported: %d | elapsed: %.3f seconds%n",
                        xmlFile, scannedRows, exportedRows, elapsedSeconds(sheetStart));
            }

        } catch (Exception e) {
            throw new RuntimeException(
                    "Error transforming XLSX file: " + xlsxFile, e);
        }
    }
    
    private static double elapsedSeconds(long start) {
        return (System.nanoTime() - start) / 1_000_000_000.0;
    }

    private static String normalizeXmlElementName(String header, int columnIndex) {
        if (header == null || header.trim().isEmpty()) {
            return "Column_" + (columnIndex + 1);
        }

        String name = header.trim();
        // Replace spaces and other unsupported characters with underscores
        name = name.replaceAll("[^\\p{L}\\p{M}\\p{N}_.-]+", "_");
        // Ensure that the element name starts with a valid character
        if (!Character.isLetter(name.codePointAt(0))
                && !name.startsWith("_")) {
            name = "_" + name;
        }
        return name;
    }
    
    
    public static void main(String[] args) {
        System.out.println("xlsx -- > XML ");
        executePipeline(Path.of("Y:/Projects/SPARRK-UA/technical/xlsx/"), Path.of("Y:/Projects/SPARRK-UA/technical/xml/"));
        
        System.out.println("XML --> RDF");
    }
}
