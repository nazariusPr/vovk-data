package org.nazarius.VovkDataFiles.csv;

import java.util.List;
import java.util.Map;
import org.apache.commons.csv.CSVRecord;

/**
 * A CSV file as it is laid out on disk.
 *
 * @param header column names in file order, including ones the entity does not have; empty for headerless files
 * @param positions index of every entity column within a record
 * @param records data rows, without the header
 */
record CsvContent(List<String> header, Map<String, Integer> positions, List<CSVRecord> records) {}
