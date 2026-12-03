import {BookOpen,Film,Gamepad2,Moon,Music2,Utensils,type LucideIcon} from 'lucide-react';

export type ThemeId='music'|'food'|'quiet'|'books'|'movies'|'games';

export type ThemeMeta={
 id:ThemeId;
 title:string;
 shortLabel:string;
 noun:string;
 inputLabel:string;
 badge:string;
 tagline:string;
 placeholder:string;
 icon:LucideIcon;
 accent:string;
 tint:string;
 prompts:string[];
};

export const THEMES:Record<ThemeId,ThemeMeta>={
 music:{
  id:'music',
  title:'Music',
  shortLabel:'Six tracks',
  noun:'track',
  inputLabel:'Track',
  badge:'SIX TRACKS',
  tagline:'Playlists, rainy-evening headphones & comfort songs',
  placeholder:'A song you want them to hear',
  icon:Music2,
  accent:'#4b2942',
  tint:'#eee3eb',
  prompts:[
   'Build a six-song playlist with me for a rainy Bengaluru evening.',
   'Six quiet, late-night tracks for headphones and zero small talk.'
  ]
 },
 food:{
  id:'food',
  title:'Food',
  shortLabel:'Six dishes',
  noun:'dish',
  inputLabel:'Dish',
  badge:'SIX DISHES',
  tagline:'Home cooking, comfort bowls & slow filter coffee',
  placeholder:'A dish worth sharing',
  icon:Utensils,
  accent:'#8b432b',
  tint:'#f6e9df',
  prompts:[
   'Six comfort dishes we could cook at home on a quiet Sunday.',
   'Six Bengaluru street-food or filter-coffee stops worth a slow walk.'
  ]
 },
 quiet:{
  id:'quiet',
  title:'Quiet nights',
  shortLabel:'Six comforts',
  noun:'ritual',
  inputLabel:'Quiet ritual',
  badge:'SIX COMFORTS · LOW-KEY',
  tagline:'For introverts, staying in & zero small talk',
  placeholder:'A quiet ritual or comfort you love',
  icon:Moon,
  accent:'#355245',
  tint:'#e3ece7',
  prompts:[
   'Six ways to spend an unhurried, phone-off evening in with zero small talk.',
   'Six small comforts for when your social battery is at 5%.'
  ]
 },
 books:{
  id:'books',
  title:'Books',
  shortLabel:'Six reads',
  noun:'book',
  inputLabel:'Book',
  badge:'SIX READS',
  tagline:'Novels, essays, poetry & quiet reading corners',
  placeholder:'A book or story worth passing along',
  icon:BookOpen,
  accent:'#6f4e28',
  tint:'#f3ecde',
  prompts:[
   'Six books or short stories that kept you company on a quiet weekend.',
   'Six pages, essays, or graphic novels you’d lend someone without explaining why.'
  ]
 },
 movies:{
  id:'movies',
  title:'Films & shows',
  shortLabel:'Six watches',
  noun:'film',
  inputLabel:'Film or show',
  badge:'SIX WATCHES',
  tagline:'Comfort cinema, animation & slow-burn rewatches',
  placeholder:'A film or series to watch together',
  icon:Film,
  accent:'#3b4768',
  tint:'#e6e9f2',
  prompts:[
   'Six comfort films or slow-burn shows for a rainy night indoors.',
   'Six underrated movies you’d gladly rewatch in comfortable silence.'
  ]
 },
 games:{
  id:'games',
  title:'Games & hobbies',
  shortLabel:'Six picks',
  noun:'pick',
  inputLabel:'Game or hobby',
  badge:'SIX PICKS',
  tagline:'Cozy games, puzzles, crafts & solo rabbit holes',
  placeholder:'A game, puzzle, or craft to share',
  icon:Gamepad2,
  accent:'#59456b',
  tint:'#ebe5f1',
  prompts:[
   'Six cozy games, puzzles, or solo rabbit holes we could nerd out over.',
   'Six two-player or solo games for a quiet afternoon indoors.'
  ]
 }
};

export const THEME_LIST=Object.values(THEMES);

export function getTheme(id?:string):ThemeMeta{
 return (id&&id in THEMES?THEMES[id as ThemeId]:THEMES.music);
}
