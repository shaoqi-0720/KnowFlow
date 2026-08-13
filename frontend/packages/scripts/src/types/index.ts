import type { ChangelogOption } from '@soybeanjs/changelog';

export interface CliOption {
  
  cwd: string;
  









  cleanupDirs: string[];
  




  ncuCommandArgs: string[];
  




  changelogOptions: Partial<ChangelogOption>;
  
  gitCommitVerifyIgnores: RegExp[];
}
