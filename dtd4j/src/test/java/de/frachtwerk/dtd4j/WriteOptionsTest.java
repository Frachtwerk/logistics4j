/*
 * Copyright (C) 2026 Frachtwerk GmbH, Leopoldstraße 7C, 76133 Karlsruhe.
 *
 * This file is part of logistics4j.
 *
 * logistics4j is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Lesser General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * logistics4j is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the
 * GNU Lesser General Public License for more details.
 *
 * You should have received a copy of the GNU Lesser General Public License
 * along with logistics4j. If not, see <http://www.gnu.org/licenses/>.
 */

package de.frachtwerk.dtd4j;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;

import de.frachtwerk.dtd4j.Tours.Codes;
import de.frachtwerk.dtd4j.Tours.Entry;
import de.frachtwerk.dtd4j.Tours.Head;
import de.frachtwerk.dtd4j.Tours.Item;
import de.frachtwerk.dtd4j.Tours.Leg;
import de.frachtwerk.dtd4j.Tours.Position;
import de.frachtwerk.dtd4j.Tours.Root;
import de.frachtwerk.dtd4j.Tours.Shipment;
import de.frachtwerk.dtd4j.Tours.Status;
import de.frachtwerk.dtd4j.Tours.Tour;
import de.frachtwerk.dtd4j.XmlLayout.NullObjects;
import de.frachtwerk.dtd4j.XmlLayout.Nulls;
import de.frachtwerk.dtd4j.XmlLayout.Overflow;
import de.frachtwerk.dtd4j.XmlLayout.Validation;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.UnaryOperator;
import org.junit.jupiter.api.Test;

/** {@code nulls: required}, {@code nullValues} and {@code maxLengths}. */
class WriteOptionsTest {

  private static final XmlLayout LAYOUT = Tours.layout();

  @Test
  void writesRequiredElementsEmptyWhereTheDtdPutsThem() {
    Position position = new Position(null, null, List.of(new Codes(List.of(entry(null, "s")))));
    Root root = root(new Head(null, null, null, null), position);
    XmlCodec codec =
        codec(b ->
            b.nulls(Nulls.REQUIRED).nullObjects(NullObjects.NULLS).validation(Validation.ERROR));

    XmlDocument document = codec.toDocument(root);
    List<String> written = codec.write(root);

    // valid against the DTD: the only problems are the warnings for the empty elements
    assertThat(document.problems())
        .extracting(Problem::severity, Problem::code, Problem::path)
        .containsExactly(
            tuple(Severity.WARNING, ProblemCode.MISSING_VALUE, "TOURS/TOUR/SHIPMENT/HEAD/ID"),
            tuple(Severity.WARNING, ProblemCode.MISSING_VALUE, "TOURS/TOUR/SHIPMENT/HEAD/STATUS"),
            tuple(Severity.WARNING, ProblemCode.MISSING_VALUE, "TOURS/TOUR/SHIPMENT/ITEM/LABEL"),
            tuple(
                Severity.WARNING,
                ProblemCode.MISSING_VALUE,
                "TOURS/TOUR/SHIPMENT/ITEM/CODES/KIND"));
    assertThat(written)
        .containsSubsequence(
            "      <HEAD>",
            "        <ID/>",
            "        <STATUS/>",
            "      </HEAD>",
            "      <ITEM>",
            "        <LABEL/>",
            "        <CODES>",
            "          <KIND/>",
            "          <VALUE>v</VALUE>",
            "          <STATE>s</STATE>",
            "        </CODES>",
            "      </ITEM>");
    assertThat(String.join("\n", written)).doesNotContain("LEG_HEAD", "SENDER", "NOTE", "COUNT");
  }

  @Test
  void leavesNullContainersOutWithNullObjectsOmit() {
    Root root = root(new Head("1", null, null, null), new Position(null, "x", null));

    XmlDocument document = codec(b -> b.nulls(Nulls.REQUIRED)).toDocument(root);

    assertThat(String.join("\n", XmlCodec.of(LAYOUT).write(document))).doesNotContain("STATUS");
    assertThat(document.problems())
        .extracting(Problem::code, Problem::path)
        .containsExactly(tuple(ProblemCode.INVALID_CONTENT, "TOURS/TOUR[1]/SHIPMENT[1]/HEAD[1]"));
  }

  @Test
  void countsMissingPropertiesAndEmptyListsAsNull() {
    Dtd dtd =
        Dtd.parse(
            "test.dtd",
            """
            <!ELEMENT R (A, B+, C?, (D | E), (F, G)?, H*)>
            <!ELEMENT A (#PCDATA)> <!ELEMENT B (#PCDATA)> <!ELEMENT C (#PCDATA)>
            <!ELEMENT D (#PCDATA)> <!ELEMENT E (#PCDATA)> <!ELEMENT F (#PCDATA)>
            <!ELEMENT G (#PCDATA)> <!ELEMENT H (#PCDATA)>
            """);
    XmlCodec codec =
        XmlCodec.of(XmlLayout.builder(dtd, "R").nulls(Nulls.REQUIRED).noDeclaration().build());
    Map<String, Object> values = new LinkedHashMap<>();
    values.put("B", List.of());
    values.put("H", List.of());

    XmlDocument document = codec.toDocument(values);

    assertThat(codec.write(document)).containsExactly("<R>", "  <A/>", "  <B/>", "</R>");
    // a choice is never required: one of its options is missing
    assertThat(document.problems())
        .extracting(Problem::code, Problem::path)
        .containsExactly(
            tuple(ProblemCode.MISSING_VALUE, "R/A"),
            tuple(ProblemCode.MISSING_VALUE, "R/B"),
            tuple(ProblemCode.INVALID_CONTENT, "R"));
  }

  @Test
  void writesTheRequiredChildrenOfARequiredContainer() {
    Dtd dtd =
        Dtd.parse(
            "test.dtd",
            """
            <!ELEMENT A (B, C+, F?)> <!ELEMENT C (D?, E)> <!ELEMENT F (E)>
            <!ELEMENT B (#PCDATA)> <!ELEMENT D (#PCDATA)> <!ELEMENT E (#PCDATA)>
            """);
    XmlCodec codec =
        XmlCodec.of(
            XmlLayout.builder(dtd, "A")
                .nulls(Nulls.REQUIRED)
                .noDeclaration()
                .indent(false)
                .nullValue("B", "b")
                .build());

    XmlDocument document = codec.toDocument(Map.of("C", List.of()));

    assertThat(codec.write(document)).containsExactly("<A><B>b</B><C><E/></C></A>");
    assertThat(document.problems())
        .extracting(Problem::code, Problem::path)
        .containsExactly(tuple(ProblemCode.MISSING_VALUE, "A/C/E"));
  }

  @Test
  void leavesRecursiveRequiredContainersEmpty() {
    Dtd dtd =
        Dtd.parse(
            "test.dtd", "<!ELEMENT R (A, C)> <!ELEMENT A (B)> <!ELEMENT B (A)> <!ELEMENT C (C)>");
    XmlCodec codec =
        XmlCodec.of(
            XmlLayout.builder(dtd, "R")
                .nulls(Nulls.REQUIRED)
                .noDeclaration()
                .indent(false)
                .build());

    XmlDocument document = codec.toDocument(Map.of());

    assertThat(codec.write(document)).containsExactly("<R><A/><C/></R>");
    assertThat(document.problems())
        .extracting(Problem::code, Problem::path)
        .containsExactly(
            tuple(ProblemCode.MISSING_VALUE, "R/A"),
            tuple(ProblemCode.MISSING_VALUE, "R/C"),
            tuple(ProblemCode.INVALID_CONTENT, "R/A[1]"),
            tuple(ProblemCode.INVALID_CONTENT, "R/C[1]"));
  }

  @Test
  void writesTheRequiredChildrenOfANullRoot() {
    Dtd dtd =
        Dtd.parse("test.dtd", "<!ELEMENT R (A, B?)> <!ELEMENT A (#PCDATA)> <!ELEMENT B (#PCDATA)>");
    XmlCodec codec =
        XmlCodec.of(
            XmlLayout.builder(dtd, "R")
                .nulls(Nulls.REQUIRED)
                .validation(Validation.ERROR)
                .noDeclaration()
                .indent(false)
                .build());
    Dtd text = Dtd.parse("text.dtd", "<!ELEMENT T (#PCDATA)>");
    XmlCodec textCodec =
        XmlCodec.of(XmlLayout.builder(text, "T").nulls(Nulls.REQUIRED).noDeclaration().build());

    XmlDocument document = codec.toDocument(null);
    XmlDocument textDocument = textCodec.toDocument(null);

    assertThat(codec.write(document)).containsExactly("<R><A/></R>");
    assertThat(document.problems())
        .extracting(Problem::severity, Problem::code, Problem::path)
        .containsExactly(tuple(Severity.WARNING, ProblemCode.MISSING_VALUE, "R/A"));
    assertThat(codec.write((Object) null)).containsExactly("<R><A/></R>");
    assertThat(textCodec.write(textDocument)).containsExactly("<T/>");
    assertThat(textDocument.problems())
        .extracting(Problem::code, Problem::path)
        .containsExactly(tuple(ProblemCode.MISSING_VALUE, "T"));
  }

  @Test
  void writesTheNullValueOfANullRoot() {
    Dtd dtd = Dtd.parse("test.dtd", "<!ELEMENT R (#PCDATA)>");
    XmlCodec codec =
        XmlCodec.of(XmlLayout.builder(dtd, "R").noDeclaration().nullValue("R", "none").build());

    assertThat(codec.write((Object) null)).containsExactly("<R>none</R>");
  }

  @Test
  void appliesTheTextOptionsToElementsWithAnyContent() {
    Dtd dtd = Dtd.parse("test.dtd", "<!ELEMENT R (A, B)> <!ELEMENT A ANY> <!ELEMENT B ANY>");
    XmlCodec codec =
        XmlCodec.of(
            XmlLayout.builder(dtd, "R")
                .noDeclaration()
                .indent(false)
                .nullValue("A", "x")
                .maxLength("B", 2)
                .build());

    assertThat(codec.write(Map.of("B", "abc"))).containsExactly("<R><A>x</A><B>ab</B></R>");
  }

  @Test
  void writesOneEmptyOccurrenceOfARequiredGroup() {
    Root root = new Root(List.of(new Tour(null)));
    XmlCodec codec = codec(b -> b.nulls(Nulls.REQUIRED).nullObjects(NullObjects.NULLS));

    List<String> written = codec.write(root);

    assertThat(codec.toDocument(root).problems())
        .extracting(Problem::code)
        .containsOnly(ProblemCode.MISSING_VALUE);

    assertThat(written)
        .containsSubsequence(
            "  <TOUR>",
            "    <SHIPMENT>",
            "      <HEAD>",
            "        <ID/>",
            "        <STATUS/>",
            "      </HEAD>",
            "      <ITEM>",
            "        <LABEL/>",
            "      </ITEM>",
            "    </SHIPMENT>",
            "  </TOUR>")
        .noneMatch(line -> line.contains("LEG_HEAD"));
  }

  @Test
  void writesNullValuesInsteadOfNull() {
    Position position =
        new Position(null, "x", List.of(new Codes(List.of(entry(null, null), entry("", null)))));
    Root root = root(new Head("1", null, new Status("c", null), null), position);
    XmlCodec codec = codec(b -> b.nulls(Nulls.OMIT).nullValue("KIND", "K").nullValue("NOTE", "-"));

    List<String> written = codec.write(root);

    assertThat(written)
        .containsSubsequence(
            "        <NOTE>-</NOTE>", "          <KIND>K</KIND>", "          <KIND></KIND>");
    assertThat(String.join("\n", written)).doesNotContain("STATE", "TEXT");
    // reading is not affected: an empty element stays empty
    Entry read =
        codec
            .read(written, Root.class)
            .tours()
            .getFirst()
            .legs()
            .getFirst()
            .shipments()
            .getFirst()
            .items()
            .getFirst()
            .positions()
            .getFirst()
            .codes()
            .getFirst()
            .entries()
            .getLast();
    assertThat(read.kind()).isEmpty();
  }

  @Test
  void writesNullValuesForMissingProperties() {
    Dtd dtd =
        Dtd.parse("test.dtd", "<!ELEMENT R (A?, B)> <!ELEMENT A (#PCDATA)> <!ELEMENT B (#PCDATA)>");
    XmlCodec codec =
        XmlCodec.of(
            XmlLayout.builder(dtd, "R").noDeclaration().indent(false).nullValue("A", "a").build());

    assertThat(codec.write(Map.of("B", "b"))).containsExactly("<R><A>a</A><B>b</B></R>");
  }

  @Test
  void cutsLongTextsOrReportsThem() {
    Root root =
        root(
            new Head("abcdef", null, new Status("😀😀😀😀", "t"), null),
            new Position(null, "xyz", null));
    XmlCodec codec =
        codec(b -> b.maxLength("ID", 3).maxLength("CODE", 3).maxLength("LABEL", 2, Overflow.ERROR));

    XmlDocument document = codec.toDocument(root);

    assertThat(String.join("\n", codec.write(document)))
        .contains("<ID>abc</ID>", "<CODE>😀😀😀</CODE>", "<LABEL>xyz</LABEL>");
    assertThat(document.problems())
        .extracting(Problem::severity, Problem::code, Problem::path)
        .containsExactly(
            tuple(Severity.ERROR, ProblemCode.VALUE_TOO_LONG, "TOURS/TOUR/SHIPMENT/ITEM/LABEL"));
    assertThatThrownBy(() -> codec.write(root))
        .isInstanceOf(Dtd4jException.class)
        .hasMessageContaining("LABEL has 3 characters, at most 2");
    assertThatThrownBy(() -> codec(b -> b.maxLength("ID", 3).overflow(Overflow.ERROR)).write(root))
        .isInstanceOf(Dtd4jException.class)
        .hasMessageContaining("VALUE_TOO_LONG");
  }

  @Test
  void reportsLongTextsOnReadingAndKeepsThem() {
    XmlCodec codec = codec(b -> b.maxLength("VALUE", 1));

    XmlDocument document = codec.read(List.of(Tours.REPEATED));

    assertThat(document.problems())
        .extracting(Problem::severity, Problem::code)
        .containsOnly(tuple(Severity.WARNING, ProblemCode.VALUE_TOO_LONG))
        .hasSize(9);
    assertThat(document.problems().getFirst().path())
        .isEqualTo("TOURS/TOUR[1]/SHIPMENT[1]/ITEM[1]/CODES[1]/VALUE[1]");
    assertThat(
            codec
                .bind(document, Root.class)
                .tours()
                .getFirst()
                .legs()
                .getFirst()
                .shipments()
                .getFirst()
                .items()
                .getFirst()
                .positions()
                .getFirst()
                .codes()
                .getFirst()
                .entries()
                .getFirst()
                .value())
        .isEqualTo("v1");
    assertThat(
            codec(b -> b.maxLength("VALUE", 1).validation(Validation.OFF))
                .read(List.of(Tours.REPEATED))
                .problems())
        .isEmpty();
  }

  @Test
  void writesAsBeforeWithoutTheOptions() {
    Root root =
        root(new Head("1", null, new Status(null, null), null), new Position(null, "x", null));

    assertThat(codec(b -> b).write(root)).isEqualTo(XmlCodec.of(LAYOUT).write(root));
    assertThat(String.join("\n", XmlCodec.of(LAYOUT).write(root))).contains("<CODE/>", "<NOTE/>");
  }

  private static Entry entry(String kind, String state) {
    return new Entry(kind, "v", state);
  }

  private static Root root(Head head, Position position) {
    Shipment shipment = new Shipment(head, List.of(new Item(List.of(position))));
    return new Root(List.of(new Tour(List.of(new Leg(null, List.of(shipment))))));
  }

  private static XmlCodec codec(UnaryOperator<XmlLayout.Builder> change) {
    return XmlCodec.of(change.apply(LAYOUT.toBuilder()).build());
  }
}
