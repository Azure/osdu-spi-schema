// Copyright 2017-2026, Schlumberger
//
// Licensed under the Apache License, Version 2.0 (the "License");
// you may not use this file except in compliance with the License.
// You may obtain a copy of the License at
//
//      http://www.apache.org/licenses/LICENSE-2.0
//
// Unless required by applicable law or agreed to in writing, software
// distributed under the License is distributed on an "AS IS" BASIS,
// WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
// See the License for the specific language governing permissions and
// limitations under the License.

package org.opengroup.osdu.schema.provider.interfaces.schemainfostore;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.withSettings;

import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Answers;
import org.opengroup.osdu.schema.exceptions.ApplicationException;
import org.opengroup.osdu.schema.model.QueryParams;
import org.opengroup.osdu.schema.model.SchemaInfo;
import org.opengroup.osdu.schema.model.SchemaInfoPage;

class ISchemaInfoStoreTest {

    private ISchemaInfoStore store;
    private QueryParams queryParams;

    @BeforeEach
    void setUp() {
        store = mock(ISchemaInfoStore.class, withSettings().defaultAnswer(Answers.CALLS_REAL_METHODS));
        queryParams = QueryParams.builder().limit(1).build();
    }

    @Test
    void getSchemaInfoPage_defaultsToFullTenantList() throws ApplicationException {
        List<SchemaInfo> schemaInfos = List.of(new SchemaInfo(), new SchemaInfo(), new SchemaInfo());
        doReturn(schemaInfos).when(store).getSchemaInfoList(queryParams, "tenant");

        SchemaInfoPage page = store.getSchemaInfoPage(queryParams, "tenant", 1);

        assertSame(schemaInfos, page.getSchemaInfos());
        assertEquals(3, page.getTotalCount());
    }

    @Test
    void getSystemSchemaInfoPage_defaultsToFullSystemList() throws ApplicationException {
        List<SchemaInfo> schemaInfos = List.of(new SchemaInfo(), new SchemaInfo());
        doReturn(schemaInfos).when(store).getSystemSchemaInfoList(queryParams);

        SchemaInfoPage page = store.getSystemSchemaInfoPage(queryParams, 1);

        assertSame(schemaInfos, page.getSchemaInfos());
        assertEquals(2, page.getTotalCount());
    }
}
