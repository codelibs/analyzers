/*
 * Copyright 2012-2025 CodeLibs Project and the Others.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND,
 * either express or implied. See the License for the specific language
 * governing permissions and limitations under the License.
 */
package org.codelibs.analysis.ja;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import java.util.regex.Pattern;

import org.apache.lucene.analysis.Analyzer;
import org.apache.lucene.analysis.TokenStream;
import org.apache.lucene.analysis.Tokenizer;
import org.apache.lucene.analysis.core.WhitespaceTokenizer;
import org.apache.lucene.analysis.tokenattributes.CharTermAttribute;
import org.apache.lucene.tests.analysis.BaseTokenStreamTestCase;
import org.junit.Test;

public class PatternConcatenationFilterTest extends BaseTokenStreamTestCase {

    @Test
    public void testBasic() throws IOException {
        final Pattern pattern1 = Pattern.compile("平成|昭和");
        final Pattern pattern2 = Pattern.compile("[0-9]+年");
        Analyzer analyzer = new Analyzer() {
            @Override
            protected TokenStreamComponents createComponents(final String fieldName) {
                final Tokenizer tokenizer = new WhitespaceTokenizer();
                return new TokenStreamComponents(tokenizer, new PatternConcatenationFilter(tokenizer, pattern1, pattern2));
            }
        };

        assertAnalyzesTo(analyzer, "平成 10年", //
                new String[] { "平成10年" }, //
                new int[] { 0 }, //
                new int[] { 6 }, //
                new int[] { 1 });
        assertAnalyzesTo(analyzer, "aaa 昭和 56年 bbb", //
                new String[] { "aaa", "昭和56年", "bbb" }, //
                new int[] { 1, 1, 1 });
        assertAnalyzesTo(analyzer, "大正 5年", //
                new String[] { "大正", "5年" }, //
                new int[] { 1, 1 });

    }

    @Test
    public void testPattern1MatchButPattern2NoMatch() throws IOException {
        final Pattern pattern1 = Pattern.compile("平成|昭和");
        final Pattern pattern2 = Pattern.compile("[0-9]+年");
        Analyzer analyzer = new Analyzer() {
            @Override
            protected TokenStreamComponents createComponents(final String fieldName) {
                final Tokenizer tokenizer = new WhitespaceTokenizer();
                return new TokenStreamComponents(tokenizer, new PatternConcatenationFilter(tokenizer, pattern1, pattern2));
            }
        };

        // pattern1 matches "平成" but next token "元年" does not match pattern2
        assertAnalyzesTo(analyzer, "平成 元年 bbb", //
                new String[] { "平成", "元年", "bbb" }, //
                new int[] { 1, 1, 1 });
    }

    @Test
    public void testPattern1MatchAtEndOfStream() throws IOException {
        final Pattern pattern1 = Pattern.compile("平成|昭和");
        final Pattern pattern2 = Pattern.compile("[0-9]+年");
        Analyzer analyzer = new Analyzer() {
            @Override
            protected TokenStreamComponents createComponents(final String fieldName) {
                final Tokenizer tokenizer = new WhitespaceTokenizer();
                return new TokenStreamComponents(tokenizer, new PatternConcatenationFilter(tokenizer, pattern1, pattern2));
            }
        };

        // pattern1 matches but it's the last token in stream
        assertAnalyzesTo(analyzer, "平成", //
                new String[] { "平成" }, //
                new int[] { 1 });
    }

    @Test
    public void testEmptyInput() throws IOException {
        final Pattern pattern1 = Pattern.compile("平成|昭和");
        final Pattern pattern2 = Pattern.compile("[0-9]+年");
        Analyzer analyzer = new Analyzer() {
            @Override
            protected TokenStreamComponents createComponents(final String fieldName) {
                final Tokenizer tokenizer = new WhitespaceTokenizer();
                return new TokenStreamComponents(tokenizer, new PatternConcatenationFilter(tokenizer, pattern1, pattern2));
            }
        };

        assertAnalyzesTo(analyzer, "", new String[0]);
    }

    @Test
    public void testLongRunOfTargetTokens() throws Exception {
        final Pattern pattern = Pattern.compile("[0-9]+");
        final Analyzer analyzer = new Analyzer() {
            @Override
            protected TokenStreamComponents createComponents(final String fieldName) {
                final Tokenizer tokenizer = new WhitespaceTokenizer();
                return new TokenStreamComponents(tokenizer, new PatternConcatenationFilter(tokenizer, pattern, pattern));
            }
        };
        final int count = 10000;
        final List<String> terms = new ArrayList<>();
        final AtomicReference<Throwable> error = new AtomicReference<>();
        // a small stack, so that a stack frame per concatenated token cannot fit
        final Thread thread = new Thread(null, () -> {
            try (TokenStream stream = analyzer.tokenStream("field", "1 ".repeat(count))) {
                final CharTermAttribute termAtt = stream.addAttribute(CharTermAttribute.class);
                stream.reset();
                while (stream.incrementToken()) {
                    terms.add(termAtt.toString());
                }
                stream.end();
            } catch (final Throwable t) {
                error.set(t);
            }
        }, "small-stack", 256 * 1024);
        thread.start();
        thread.join();

        assertNull(error.get());
        assertEquals(List.of("1".repeat(count)), terms);
        analyzer.close();
    }

}
