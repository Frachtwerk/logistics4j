# Changelog

## Version `0.10.0-SNAPSHOT`

### 🌟 Features

### 🐞 Bug Fixes

### 🔨 Dependency Upgrades

## Version `0.9.0`

### 🌟 Features

- `ais-scan4j`: `AisScan.Field` names the fields of a scan; `AisReadResult.problems(AisScan.Field)` returns the problems of one field without a hand-written property name

### 💥 Breaking Changes

- `ais-scan4j`: with the overload `AisReadResult.problems(AisScan.Field)`, a call with the literal `null` is ambiguous and needs a cast, e.g. `problems((String) null)`; calls with a `String` or a `String` variable are not affected

### 🐞 Bug Fixes

- `ais-scan4j`: `AisReadResult.problems(String)` returns an empty list for an unknown name instead of all problems without a field

### 🔨 Dependency Upgrades

## Version `0.8.0`

### 🌟 Features

- `dtd4j`: `nulls: required` writes a null value as an empty element where the content model requires the element and leaves it out where it is optional; a required container gets its required children; each empty required element is reported as `MISSING_VALUE` warning
- `dtd4j`: `nullValues` writes a fixed text instead of null for elements the application does not fill
- `dtd4j`: `maxLengths` limits the text of elements in characters, which a DTD cannot express: writing truncates (`overflow: truncate`, default) or reports `VALUE_TOO_LONG` as error (`overflow: error`, also per element); reading reports longer values with the severity of `validation` and keeps them
- `dtd4j`: new problem codes `MISSING_VALUE` and `VALUE_TOO_LONG`

### 🐞 Bug Fixes

### 🔨 Dependency Upgrades

- Upgraded github/codeql-action from 4.39.4 to 4.39.5

## Version `0.7.0`

### 🌟 Features

### 💥 Breaking Changes

- `fortras4j`: a `time` of zeros is midnight; it is read as empty only with `null: zeros`, like `datetime`
- `xml-status4j`: the module is removed; use `dtd4j` with the DTD, a layout and the model classes of the application (deprecated since 0.6.0)
- `fortras4j`: `date`, `time` and `datetime` resolve strictly: a day or time that does not exist, e.g. `31022026` or `2400`, is reported as `INVALID_VALUE`; before, it was moved to another day without a problem

### 🐞 Bug Fixes

- `fortras4j`: a `valuePrefix` counts towards the length of a read value only where the line carries it; a full field without the prefix reported `VALUE_TOO_LONG`
- `fortras4j`: the values of `first` and `required` constraints are compared as the field holds them, e.g. `"001"` matches the integer 1; values that do not fit the field or are empty are layout errors
- `fortras4j`: a value a field type cannot write is reported as `INVALID_VALUE` instead of failing the writer with an exception
- `fortras4j`: a `decimal` with `point: explicit` reports a value with an exponent, e.g. `1E3`, as `INVALID_VALUE`; before, it was read as 1000

### 🔨 Dependency Upgrades

- Upgraded com.diffplug.spotless:spotless-maven-plugin from 3.11.0 to 3.12.0
- Upgraded github/codeql-action from 4.39.3 to 4.39.4

## Version `0.6.0`

### 🌟 Features

- `dtd4j`: new module for XML files described by one or more DTDs: lossless reading, validation against the content models reported as problems, binding to own classes with repeated groups as objects, writing in the order of the DTD; the DTD and a YAML layout (`properties`, `groups`, `nulls`, `nullObjects`, `order`, `lineBreaks`, `doctype`, `validation`) come from the application
- `xml-status4j`: `XmlStatusFormat`, `XmlStatusCodec` and `XmlStatusConfig` are deprecated in favour of `dtd4j`

### 🐞 Bug Fixes

### 🔨 Dependency Upgrades

## Version `0.5.0`

### 🌟 Features

- `xml-status4j`: option `order` (`alphabetical`, `dtd`); `dtd` writes the elements in the order of the DTD
- `xml-status4j`: option `nullObjects` (`nulls`, `omit`); `omit` leaves out null containers such as `VER` while null values follow `nulls`

### 💥 Breaking Changes

- `fortras4j`: options under `defaults` that no field of their type reads are layout errors; before, a misspelled option was ignored
- `fortras4j`: the layout booleans `trimTrailingSpaces`, `strict`, `required` and `skipEmpty` accept only `true`, `false`, `yes` and `no`; other values were read as `false`
- `xml-status4j`: the model follows the repetitions of the DTD: `Fahrt` holds `FahrtAbschnitt`s (`FAR?, SDG+`), `PositionsDaten` holds `Position`s and `Position` holds `BarcodeDaten` (`BCD`) with `Barcode`s; element keys move accordingly, e.g. `FahrtAbschnitt.sendungsdaten`
- `xml-status4j`: `STA_LAT` and `STA_LNG` follow `STA_UNTE_FORM` (only visible with `order: dtd`)

### 🐞 Bug Fixes

- `xml-status4j`: repeated `FAR`/`SDG` groups in a `FAHRT` and repeated groups in `POSI` and `BCD` are read completely instead of keeping only the last one

### 🔨 Dependency Upgrades

## Version `0.4.0`

### 🌟 Features

- `fortras4j`: text option `control` (`replace`, `error`, `keep`) for control characters, line and paragraph separators when writing; `replace` (default) writes a space, now also for tabs and other control characters (line breaks as before)
- `fortras4j`: layout option `minLineLength`; shorter lines are reported as `LINE_TOO_SHORT`
- `fortras4j`: the reader removes line terminators left at the end of a line, e.g. CR after splitting at LF

### 🐞 Bug Fixes

- `xml-status4j`: `doctype: reject` also rejects a `DOCTYPE` with an internal subset over several lines; `ignore` removes it completely

### 🔨 Dependency Upgrades

## Version `0.3.0`

### 🌟 Features

- `xml-status4j`: option `nulls` (`empty`, `nil`, `omit`) decides how null values are written

### 🐞 Bug Fixes

- `fortras4j`: `overflow: truncate` (default of `string`) cuts too long text instead of reporting `VALUE_TOO_LONG`; an own `maxLength` stays a hard limit
- `xml-status4j`: null values are written as empty elements instead of `xsi:nil` (`nulls: nil` keeps the old output)

### 🔨 Dependency Upgrades

- Upgraded softprops/action-gh-release from 3.0.3 to 3.0.4

## Version `0.2.0`

### 🌟 Features

- `fortras4j`: value rules (`rules`) restrict a field's values depending on other fields of the record
- `fortras4j`: field type `datetime` (`LocalDateTime`) with `pattern`
- `fortras4j`: `FortrasReader.widthsIn(charset)` and `FortrasWriter.widthsIn(charset)` count positions, lengths and `maxLineLength` in bytes of a charset
- `ais-scan4j`: status codes per scan type and the timestamp pattern come from the layout; new `statusCodesFor(scanType)`
- `ais-scan4j`: `AisScans.of(schemas, layoutId)` for a layout that extends the bundled one
- `ais-scan4j`: `AisScans.widthsIn(charset)` for byte widths
- `xml-status4j`: `XmlStatusConfig` (builder or YAML) and `XmlStatusCodec` configure charset, declaration, indentation, line breaks in values, DOCTYPE handling and element names; `XmlStatusFormat` keeps the behaviour of 0.1.0

### 💥 Breaking Changes

- `ais-scan4j`: removed `AisScans.allowedStatusCodes(String)`; use `statusCodesFor(scanType)` on an instance

### 🐞 Bug Fixes

- `fortras4j`: a boolean field with blank text is written as an empty field instead of failing with a `NullPointerException`

### 🔨 Dependency Upgrades

## Version `0.1.0`

### 🌟 Features

- `fortras4j`: layout-driven reader and writer for FORTRAS and other fixed-width files
- `ais-scan4j`: reader and writer for AIS scans
- `xml-status4j`: model, reader and writer for XML status files

### 🐞 Bug Fixes

### 🔨 Dependency Upgrades

- Upgraded tools.jackson:jackson-bom from 3.2.4 to 3.3.0
- Upgraded org.apache.maven.plugins:maven-compiler-plugin from 3.15.0 to 3.16.0
