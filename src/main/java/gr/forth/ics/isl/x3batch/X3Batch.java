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
import java.util.Set;
import java.util.HashSet;
import java.util.stream.Stream;
import javax.xml.stream.XMLOutputFactory;
import javax.xml.stream.XMLStreamWriter;
import javax.xml.stream.XMLStreamException;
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

    // Group definitions use normalized XML header names.
    private static final Map<String, Map<String, List<String>>> MULTIVALUED_GROUPS = Map.of(
            "Artworks", Map.of("Material", List.of("Матеріали", "Material_AAT_ID", "Material_TERM"), 
                    "Technique", List.of("Техніка","Technique_AAT_ID","Technique_Term"))
            );

    // Only these columns may repeat a single value across a group.
    private static final Set<String> BROADCAST_COLUMNS = Set.of("Матеріали","Техніка");
    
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

                            writeRowElements(writer, sheetName, headers, values,
                                    filename, row.getRowNum() + 1);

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
    
    private static void writeRowElements(XMLStreamWriter writer,
            String sheetName, List<String> headers, List<String> values,
            String filename, int rowNumber) throws XMLStreamException {

        Map<String, List<String>> groups = MULTIVALUED_GROUPS.getOrDefault(
                sheetName, Map.of());
        Set<String> processedGroups = new HashSet<>();

        for (int j = 0; j < headers.size(); j++) {
            String header = headers.get(j);
            String groupName = null;
            for (Map.Entry<String, List<String>> group : groups.entrySet()) {
                if (group.getValue().contains(header)) {
                    groupName = group.getKey();
                    break;
                }
            }
            if (groupName == null) {
                writer.writeCharacters("\n        ");
                writer.writeStartElement(header);
                writer.writeCharacters(values.get(j));
                writer.writeEndElement();
            } else if (processedGroups.add(groupName)) {
                writeMultivaluedGroup(writer, groupName, groups.get(groupName),
                        headers, values, filename, sheetName, rowNumber);
            }
        }
    }

    private static void writeMultivaluedGroup(XMLStreamWriter writer,
            String groupName, List<String> columns, List<String> headers,
            List<String> values, String filename, String sheetName,
            int rowNumber) throws XMLStreamException {

        Map<String, String[]> groupedValues = new LinkedHashMap<>();
        int maxValues = 0;
        for (String column : columns) {
            int index = headers.indexOf(column);
            String value = index >= 0 ? values.get(index) : "";
            // Preserve empty positions to avoid shifting the ID/term association.
            String[] parts = value.split(";", -1);
            groupedValues.put(column, parts);
            maxValues = Math.max(maxValues, parts.length);
        }

        for (Map.Entry<String, String[]> entry : groupedValues.entrySet()) {
            String[] parts = entry.getValue();
            boolean broadcast = parts.length == 1 && BROADCAST_COLUMNS.contains(entry.getKey());
            if (!broadcast && parts.length != maxValues
                    && !(parts.length == 1 && parts[0].trim().isEmpty())) {
                System.err.printf("Unequal group lengths: %s | %s | row %d | %s | %s: %d (expected %d)%n",
                        filename, sheetName, rowNumber, groupName, entry.getKey(), parts.length, maxValues);
            }
        }

        for (int i = 0; i < maxValues; i++) {
            Map<String, String> groupValues = new LinkedHashMap<>();
            boolean hasPositionalValue = false;
            for (Map.Entry<String, String[]> entry : groupedValues.entrySet()) {
                String[] parts = entry.getValue();
                boolean broadcast = parts.length == 1 && BROADCAST_COLUMNS.contains(entry.getKey());
                String value = broadcast ? parts[0].trim()
                        : i < parts.length ? parts[i].trim() : "";
                groupValues.put(entry.getKey(), value);
                // Do not create a spurious group solely from a replicated label.
                if (!value.isEmpty() && (!broadcast || i == 0)) {
                    hasPositionalValue = true;
                }
            }
            if (!hasPositionalValue) {
                continue;
            }
            writer.writeCharacters("\n        ");
            writer.writeStartElement(groupName);
            for (Map.Entry<String, String> entry : groupValues.entrySet()) {
                writer.writeCharacters("\n            ");
                writer.writeStartElement(entry.getKey());
                writer.writeCharacters(entry.getValue());
                writer.writeEndElement();
            }
            writer.writeCharacters("\n        ");
            writer.writeEndElement();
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
        executePipeline(Path.of("Y:/Projects/SPARRK-UA/technical/xlsx/"), Path.of("Y:/Projects/SPARRK-UA/technical/xml/v2/"));
        
        System.out.println("XML --> RDF");
    }
}
