import { ActivatedRoute, convertToParamMap } from '@angular/router';

import { convertirId, lireIdRoute } from './route-id';

function route(params: Record<string, string>): ActivatedRoute {
  return { snapshot: { paramMap: convertToParamMap(params) } } as unknown as ActivatedRoute;
}

describe('convertirId', () => {
  it.each(['1', '7', '42', '9007199254740991'])('accepte « %s »', (brut) => {
    expect(convertirId(brut)).toBe(Number(brut));
  });

  it.each(['abc', '0', '-1', '1.5', '1e3', '07', ' 7', '7 ', '', '+7', '0x10', '9007199254740993'])(
    'refuse « %s »',
    (brut) => {
      expect(convertirId(brut)).toBeNull();
    },
  );

  it('refuse null et undefined', () => {
    expect(convertirId(null)).toBeNull();
    expect(convertirId(undefined)).toBeNull();
  });
});

describe('lireIdRoute', () => {
  it('lit le paramètre id par défaut', () => {
    expect(lireIdRoute(route({ id: '12' }))).toBe(12);
  });

  it('lit un autre paramètre si on le nomme', () => {
    expect(lireIdRoute(route({ formationId: '3' }), 'formationId')).toBe(3);
  });

  it('renvoie null si le paramètre est absent ou invalide', () => {
    expect(lireIdRoute(route({}))).toBeNull();
    expect(lireIdRoute(route({ id: 'abc' }))).toBeNull();
  });
});
