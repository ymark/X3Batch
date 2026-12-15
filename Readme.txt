X3Batch - Convert Excel workbooks to RDF
=========================================

X3Batch converts Excel workbooks (.xlsx) to XML, then applies the supplied
X3ML mappings to generate RDF files. You will find the final files in
OUTPUT_RDF.

Before you start
----------------

You need Java Runtime Environment (JRE) 17 or later. Java 17 is recommended.
X3Batch.jar includes the required Java libraries.

If you received a ZIP file, extract the entire archive to a folder where
you can create files and folders. Keep INPUT_XLSX and X3ML alongside
X3Batch.jar. Leave the folder names unchanged.

The X3ML folder contains the schema mappings and generator policy.
You do not need to edit these files.

How to run X3Batch
------------------

1. Copy the .xlsx files you want to convert into INPUT_XLSX.

2. Open a command prompt or terminal in the folder containing X3Batch.jar.

   On Windows, open that folder in File Explorer, click the address bar,
   type cmd and press Enter.

   On macOS or Linux, open Terminal and use cd to change to that folder.

3. Run X3Batch with the following command.

       java -jar X3Batch.jar

   Keep the window open until the command finishes. Check the messages
   for errors.

4. Open OUTPUT_RDF to find your RDF files.

Where to find the results
-------------------------

X3Batch automatically creates two folders alongside X3Batch.jar.

   OUTPUT_RDF        Final RDF files generated using the X3ML mappings.
   XML_INTERMEDIATE  Temporary XML versions of the input workbooks.

Before running another batch, save a copy of any results you want to keep
and make sure INPUT_XLSX contains only the workbooks for the new batch.
