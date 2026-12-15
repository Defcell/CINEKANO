import unittest
from unittest.mock import patch
import server

class MatchingTests(unittest.TestCase):
    def test_conflicting_shared_identifier_keeps_original_artwork(self):
        def tmdb(path, **values):
            return {'results': [{'id': 42, 'name': 'Space', 'first_air_date': '2025-01-01'}]}
        def watchmode(path, **values):
            return {'title_results': [{'id': 10, 'name': 'Space', 'type': 'tv_series', 'year': 2025}]} if path == '/search/' else {'tmdb_id': 99}
        with patch.object(server, 'TMDB_KEY', 'synthetic'), patch.object(server, 'WATCHMODE_KEY', 'synthetic'), patch.object(server, 'tmdb', tmdb), patch.object(server, 'watchmode', watchmode):
            self.assertEqual({'backdrop': '', 'logo': ''}, server.artwork('Space', [], 'tv', 2025, 'en-US'))

    def test_matching_original_logo_and_backdrop(self):
        def tmdb(path, **values):
            if path.startswith('/search/'):
                return {'results': [{'id': 42, 'name': 'Space', 'first_air_date': '2025-01-01'}, {'id': 20, 'name': 'Space', 'first_air_date': '1990-01-01'}]}
            return {'backdrops': [{'file_path': '/space.jpg', 'width': 1920}], 'logos': [{'file_path': '/title.png', 'iso_639_1': 'en'}]}
        def watchmode(path, **values):
            return {'title_results': [{'id': 10, 'name': 'Space', 'type': 'tv_series', 'year': 2025}]} if path == '/search/' else {'tmdb_id': 42}
        with patch.object(server, 'WATCHMODE_KEY', 'synthetic'), patch.object(server, 'tmdb', tmdb), patch.object(server, 'watchmode', watchmode):
            actual = server.artwork('Space', [], 'tv', 2025, 'en-US')
            self.assertTrue(actual['backdrop'].endswith('/space.jpg'))
            self.assertTrue(actual['logo'].endswith('/title.png'))

    def test_ambiguous_titles_do_not_show_a_random_image(self):
        with patch.object(server, 'WATCHMODE_KEY', ''), patch.object(server, 'tmdb', return_value={'results': [{'id': 1, 'name': 'Space'}, {'id': 2, 'name': 'Space'}]}):
            self.assertEqual({'backdrop': '', 'logo': ''}, server.artwork('Space', [], 'tv', 0, 'en-US'))

if __name__ == '__main__':
    unittest.main()
