#!/usr/bin/perl
# Dump every market: id, name, size, faction, system, industries, max supply per commodity,
# disruption timers and threatinc memory keys. Usage: perl markets.pl campaign.xml > out.tsv
use strict; use warnings;
local $/; open my $fh, '<:raw', $ARGV[0] or die; my $s = <$fh>; close $fh;

my (@stack, %z, @markets);
my $text = '';
while ($s =~ /(<[^>]*>)|([^<]+)/g) {
  if (defined $2) { $text .= $2; next; }
  my $t = $1;
  next if $t =~ /^<\?/;
  if ($t =~ m{^</([\w.\$-]+)>}) {
    my $el = pop @stack; $el->{text} = $text; $text = '';
    close_el($el);
    next;
  }
  $t =~ m{^<([\w.\$-]+)(.*?)(/?)>$}s or next;
  my ($tag, $a, $selfclose) = ($1, $2, $3);
  my %at; while ($a =~ /([\w.-]+)="([^"]*)"/g) { $at{$1} = $2 }
  my $el = { tag => $tag, at => \%at, parent => $stack[-1] };
  $text = '';
  open_el($el);
  if ($selfclose) { $el->{text} = ''; close_el($el) } else { push @stack, $el }
}

sub mk { my $e = shift; while ($e) { return $e->{mkt} if $e->{mkt}; $e = $e->{parent} } undef }
sub path { my ($e, $n) = @_; my @p; while ($e && $n--) { unshift @p, $e->{tag}; $e = $e->{parent} } join '>', @p }

sub open_el {
  my $e = shift; my $at = $e->{at};
  if (defined $at->{z}) { $z{$at->{z}} = $e }
  if (($e->{tag} eq "Market" || ($at->{cl}//"") eq "Market") && defined $at->{z}) {
    $e->{mkt} = { z => $at->{z}, ind => [], com => {}, disr => {}, mem => {} };
    push @markets, $e->{mkt};
  }
  my $p = $e->{parent}; return unless $p;
  # containing location of an entity: direct child cL
  if ($e->{tag} eq "l" && defined $at->{ref} && ($p->{tag} eq "Sstm" || ($p->{at}{cl}//"") eq "Sstm")) { $p->{hlocref} = $at->{ref} }
  if ($e->{tag} eq 'cL' && !$p->{cL}) { $p->{cL} = $at->{ref} // $at->{z} }
  my $m = mk($p); return unless $m;
  my $pt = $p->{tag};
  if ($p->{mkt} && $e->{tag} eq "accessibilityMod") { $m->{acc} = $at->{fB} }
  if ($p->{mkt} && $e->{tag} eq 'primaryEntity') { $m->{pe} = $at->{ref} // $at->{z} }
  if ($pt eq 'commodities' && $p->{parent}{mkt} && $e->{tag} eq 'COMkt') {
    $m->{com}{$at->{c}} = $at->{mS};
  }
  if ($pt eq 'industries' && $p->{parent}{mkt} && defined $at->{id}) {
    push @{$m->{ind}}, "$at->{id}";
  }
  if ($e->{tag} eq 'MExp' && ($at->{k} // '') =~ /^\$core_disrupted_?(.*)/) {
    $m->{disr}{$1//""} = $at->{t} if path($e, 4) =~ /^Market>memory>e>MExp$/ || 1;
  }
}

sub close_el {
  my $e = shift; my $p = $e->{parent};
  if ($e->{tag} eq "l" && $p && ($p->{tag} eq "Sstm" || ($p->{at}{cl}//"") eq "Sstm") && $e->{text} =~ /^\s*(-?[\d.]+)\|(-?[\d.]+)/) { $p->{hloc} = "$1,$2" }
  if ($e->{tag} eq 'j0' && $p && $e->{text} =~ /"f0":"([^"]*)"/) { $p->{name} = $1 }
  return unless $p;
  if ($p->{mkt}) {
    my $m = $p->{mkt};
    for my $f (qw(id name size factionId)) { $m->{$f} = $e->{text} if $e->{tag} eq $f && !defined $m->{$f} }
  }
  # memory entries: Market>memory>d>e : <st>key</st><fp|bp|st>val
  if ($e->{tag} eq 'e' && $p->{tag} eq 'd' && $p->{parent} && $p->{parent}{tag} eq 'memory'
      && $p->{parent}{parent} && $p->{parent}{parent}{mkt}) {
    # handled via kids below
  }
  if ($p->{tag} eq "e") { (my $tx = $e->{text}) =~ s{^\s+|\s+$}{}g; push @{$p->{kids}}, $tx }
  if ($e->{tag} eq 'e' && $p->{tag} eq 'd' && $p->{parent} && $p->{parent}{tag} eq 'memory'
      && $p->{parent}{parent} && $p->{parent}{parent}{mkt} && $e->{kids} && @{$e->{kids}} >= 2) {
    my ($k, $v) = @{$e->{kids}};
    $p->{parent}{parent}{mkt}{mem}{$k} = $v if $k =~ /^\$threatinc/;
  }
  delete $e->{kids};
}

for my $m (@markets) {
  next unless defined $m->{id};
  my $pe = defined $m->{pe} ? $z{$m->{pe}} : undef;
  my $sys = '';
  if ($pe && defined $pe->{cL} && $z{$pe->{cL}}) { my $l = $z{$pe->{cL}}; $sys = $l->{at}{bN} // $l->{at}{dN} // $l->{tag}; $m->{hloc} = $l->{hloc}; if (!$m->{hloc} && $l->{hlocref} && $z{$l->{hlocref}} && ($z{$l->{hlocref}}{text}//"") =~ /(-?[\d.]+)\|(-?[\d.]+)/) { $m->{hloc} = "$1,$2" } }
  my $com = join ',', map { "$_=$m->{com}{$_}" } grep { ($m->{com}{$_} // 0) > 0 } sort keys %{$m->{com}};
  my $dis = join ',', map { "$_=" . int($m->{disr}{$_}) } sort keys %{$m->{disr}};
  my $mem = join ',', map { "$_=$m->{mem}{$_}" } sort keys %{$m->{mem}};
  print join("\t", $m->{factionId} // '', $sys, $m->{name} // '', $m->{id}, $m->{size} // '',
    join(",", @{$m->{ind}}), $com, $dis, $mem, $m->{acc} // "", $m->{hloc} // ""), "\n";
}
