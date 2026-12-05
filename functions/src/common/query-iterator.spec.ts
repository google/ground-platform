/**
 * Copyright 2026 The Ground Authors.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

import { Query } from 'firebase-admin/firestore';
import { QueryIterator, leftOuterJoinSorted } from './query-iterator';

type Doc = { id: string };

/**
 * Returns a fake query over `ids` supporting what QueryIterator uses, and the
 * number of pages fetched so far.
 */
function fakeQuery(ids: string[]) {
  const pages = { fetched: 0 };
  const make = (start: number, limit = Infinity): unknown => ({
    limit: (n: number) => make(start, n),
    startAfter: (doc: Doc) => make(ids.indexOf(doc.id) + 1, limit),
    get: async () => {
      pages.fetched++;
      const docs = ids.slice(start, start + limit).map(id => ({ id }));
      return { size: docs.length, docs };
    },
  });
  return { query: make(0) as Query, pages };
}

async function drain<T>(iterator: AsyncIterator<T>): Promise<T[]> {
  const items: T[] = [];
  for (
    let item = await iterator.next();
    !item.done;
    item = await iterator.next()
  )
    items.push(item.value);
  return items;
}

async function* iterate<T>(items: T[]): AsyncGenerator<T> {
  yield* items;
}

describe('QueryIterator', () => {
  it('returns every document, fetching one page at a time', async () => {
    const { query, pages } = fakeQuery(['a', 'b', 'c', 'd', 'e']);

    const docs = await drain(new QueryIterator(query, 2));

    expect(docs.map(doc => doc.id)).toEqual(['a', 'b', 'c', 'd', 'e']);
    // Three pages of documents, then an empty one to find the end.
    expect(pages.fetched).toBe(4);
  });

  it('finds the end when the last page is full', async () => {
    const { query, pages } = fakeQuery(['a', 'b', 'c', 'd']);

    const docs = await drain(new QueryIterator(query, 2));

    expect(docs.map(doc => doc.id)).toEqual(['a', 'b', 'c', 'd']);
    expect(pages.fetched).toBe(3);
  });

  it('is done straight away for a query with no results', async () => {
    const { query } = fakeQuery([]);

    expect(await new QueryIterator(query, 2).next()).toEqual({
      value: undefined,
      done: true,
    });
  });
});

describe('leftOuterJoinSorted()', () => {
  const key = (item: string) => item[0];

  async function join(left: string[], right: string[]) {
    return drain(leftOuterJoinSorted(iterate(left), key, iterate(right), key));
  }

  it('pairs each left item with every right item with the same key', async () => {
    expect(await join(['a', 'b'], ['a1', 'a2', 'b1'])).toEqual([
      ['a', 'a1'],
      ['a', 'a2'],
      ['b', 'b1'],
    ]);
  });

  it('pairs left items with no match with undefined', async () => {
    expect(await join(['a', 'b', 'c'], ['b1'])).toEqual([
      ['a', undefined],
      ['b', 'b1'],
      ['c', undefined],
    ]);
  });

  it('skips right items with no left item', async () => {
    expect(await join(['b', 'd'], ['a1', 'b1', 'c1', 'e1'])).toEqual([
      ['b', 'b1'],
      ['d', undefined],
    ]);
  });

  it('returns nothing when there are no left items', async () => {
    expect(await join([], ['a1'])).toEqual([]);
  });
});
