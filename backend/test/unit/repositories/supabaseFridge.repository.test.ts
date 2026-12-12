import { afterEach, describe, expect, it, vi } from 'vitest';
import { SupabaseFridgeRepository } from '../../../src/repositories/supabaseFridge.repository.js';

const CONFIG = {
  supabaseUrl: 'https://example.supabase.co',
  supabaseAnonKey: 'anon-key',
};

describe('SupabaseFridgeRepository', () => {
  afterEach(() => {
    vi.unstubAllGlobals();
  });

  it('scopes listMyFridges to the authenticated user_id', async () => {
    const fetchMock = vi.fn(async () => {
      return new Response(
        JSON.stringify([
          {
            role: 'EDITOR',
            fridge: { id: 'fridge-1', name: 'Tủ chung' },
          },
        ]),
        { status: 200, headers: { 'Content-Type': 'application/json' } },
      );
    });
    vi.stubGlobal('fetch', fetchMock);

    const repo = new SupabaseFridgeRepository(CONFIG);
    const fridges = await repo.listMyFridges('jwt-member', 'user-abc');

    expect(fetchMock).toHaveBeenCalledTimes(1);
    const [url] = fetchMock.mock.calls[0] as unknown as [string, RequestInit];
    expect(url).toContain('/rest/v1/fridge_members');
    expect(url).toContain('user_id=eq.user-abc');
    expect(fridges).toEqual([{ id: 'fridge-1', name: 'Tủ chung', role: 'EDITOR' }]);
  });
});
